"""Unified cross-platform chat economy router (Twitch, YouTube, TikTok) for Stream Hub 2.0."""
from __future__ import annotations

import contextvars
import copy
import logging
import time
import uuid
from typing import Any, Awaitable, Callable, Optional

logger = logging.getLogger("hub.economy")

_SUPPRESS_CHAT_REPLY: contextvars.ContextVar[bool] = contextvars.ContextVar(
    "spd_suppress_chat_reply", default=False
)
_CURRENT_REPLY_CMD: contextvars.ContextVar[str] = contextvars.ContextVar(
    "current_reply_cmd", default=""
)

from hub.app.db import DEFAULT_COUNTERS, HubDatabase
from hub.app.services.bestiary import BestiaryService
from hub.app.services.hero_name import HeroNameService
from hub.app.services.promos import PromoService

NATIVE_DEPTH: dict[str, int] = {
    "rat": 1, "albino": 1, "snake": 1, "gnoll": 2, "crab": 3, "slime": 4,
    "swarm": 3, "thief": 4, "skeleton": 6, "dm100": 7, "guard": 7,
    "necromancer": 8, "bat": 11, "brute": 11, "shaman": 11, "spinner": 12,
    "ghoul": 14, "elemental": 16, "warlock": 16, "monk": 17, "golem": 18,
    "succubus": 19, "eye": 21, "scorpio": 23,
}

VALID_MONSTERS: frozenset[str] = frozenset(NATIVE_DEPTH.keys())
VALID_SLOTS: tuple[str, ...] = ("weapon", "armor", "ring", "artifact", "misc")
DEATH_COST_EXEMPT_COMMANDS: frozenset[str] = frozenset({
    "heal", "bee", "summon_bee", "ward", "ring_of_wealth", "row",
    "corrupt_ally", "corruptally", "buff", "cleanse", "dew",
})
DEATH_COST_FACTOR: float = 1.5
SUMMON_COOLDOWN_SEC: int = 60
KESHA_GLOBAL_COOLDOWN_SEC: int = 60
KESHA_USER_COOLDOWN_SEC: int = 600
PACT_TOTAL: int = 16

WAND_TIER_MAP: dict[str, int] = {
    "common": 0,
    "uncommon": 1,
    "rare": 2,
    "veryrare": 3,
    "very_rare": 3,
}

# Canonical chat command -> (game_command_name, cost_config_key, display_label)
SIMPLE_SPEND_COMMANDS: dict[str, tuple[str, str, str]] = {
    "gas": ("gas", "cost_per_gas", "Gas"),
    "scroll": ("scroll", "cost_per_scroll", "Scroll"),
    "trap": ("trap", "cost_per_trap", "Trap"),
    "plant": ("plant", "cost_per_plant", "Plant"),
    "bomb": ("bomb", "cost_per_bomb", "Bomb"),
    "transmute": ("transmute", "cost_per_transmute", "Transmute"),
    "bee": ("summon_bee", "cost_per_ally_bee", "Allied Bee"),
    "ward": ("ward", "cost_per_ward", "Ward"),
    "buff": ("buff", "cost_per_buff", "Buff"),
    "debuff": ("debuff", "cost_per_debuff", "Debuff"),
    "heal": ("heal", "cost_per_heal", "Heal"),
    "cleanse": ("cleanse", "cost_per_cleanse", "Cleanse"),
    "dew": ("dew", "cost_per_dew", "Dewdrop"),
    "corruptally": ("corrupt_ally", "cost_per_corrupt_ally", "Corrupt Ally"),
    "hex": ("hex", "cost_per_hex", "Hex"),
    "degrade": ("degrade", "cost_per_degrade", "Degrade"),
    "sabotage": ("sabotage", "cost_per_sabotage", "Sabotage"),
    "row": ("ring_of_wealth", "cost_per_ring_of_wealth", "Ring of Wealth"),
}


def dungeon_region(depth: int) -> int:
    """0=sewers, 1=prison, 2=caves, 3=city, 4=halls — matches Java StreamingCommandHandler."""
    return (max(1, int(depth)) - 1) // 5


def early_spawn_multiplier(depth: int, native: int) -> int:
    """When depth < native: return 1, 2, or 3 (tier steps => +0%, +20%, +40%)."""
    cur_r = dungeon_region(depth)
    nat_r = dungeon_region(native)
    if cur_r < nat_r:
        if nat_r == 1:
            return 2 if cur_r == 0 else 1
        if nat_r == 2:
            if cur_r == 0:
                return 3
            if cur_r == 1:
                return 2
            return 1
        if nat_r >= 3:
            if cur_r <= 1:
                return 3
            if cur_r == 2:
                return 2
            return 1
    if cur_r == nat_r == 2 and depth < native:
        return 2
    return 1


def compute_spawn_cost(
    monster: str,
    economy_cfg: dict[str, Any],
    depth: Optional[int] = None,
) -> int:
    """Late discount (50%) when deeper than native; early surcharge (+20%/+40%) when shallower."""
    mob = (monster or "").strip().lower()
    costs = economy_cfg.get("cost_per_monster") or {}
    base = int(costs.get(mob, economy_cfg.get("default_monster_cost", 100)))
    native = NATIVE_DEPTH.get(mob)
    if depth is None or native is None or depth <= 0:
        return max(1, base)
    if depth > native:
        return max(1, base // 2)
    if depth < native:
        tier = early_spawn_multiplier(depth, native)
        factor = 1.0 + 0.20 * (tier - 1)
        return max(1, int(round(base * factor)))
    return max(1, base)


def parse_chat_command(raw_message: str) -> tuple[Optional[str], list[str]]:
    text = (raw_message or "").strip()
    if not text.startswith("!"):
        return None, []
    body = text[1:].strip()
    if not body:
        return None, []
    parts = body.split()
    return parts[0].lower(), parts[1:]


class EconomyService:
    """Handles chat earning, commands, spends, community events, and game lifecycle hooks."""

    def __init__(
        self,
        db: HubDatabase,
        promos: PromoService,
        bestiary: BestiaryService,
        hero_name: HeroNameService,
        *,
        bot_username: str = "daltongoesslow",
        commands_doc_url: str = "",
        get_game_snapshot: Optional[Callable[[], dict[str, Any]]] = None,
        send_game_command: Optional[Callable[[str, dict[str, Any]], Awaitable[dict[str, Any]]]] = None,
        on_companion_event: Optional[Callable[[str, dict[str, Any]], Awaitable[None]]] = None,
        on_chat_reply: Optional[Callable[[str, str, Optional[str]], Awaitable[None]]] = None,
        on_bot_reply: Optional[Callable[[str, str, str], Awaitable[None]]] = None,
        on_tts_speak: Optional[Callable[[str, Optional[str], str], Awaitable[None]]] = None,
        on_link_command: Optional[Callable[..., Awaitable[dict[str, Any]]]] = None,
    ):
        self.db = db
        self.promos = promos
        self.bestiary = bestiary
        self.hero_name = hero_name
        self.bot_username = bot_username.strip().lower()
        self.commands_doc_url = commands_doc_url
        self._get_game_snapshot = get_game_snapshot or (lambda: {})
        self._send_game_command = send_game_command
        self._on_companion_event = on_companion_event
        self._on_chat_reply = on_chat_reply
        self._on_bot_reply = on_bot_reply
        self._on_tts_speak = on_tts_speak
        self._on_link_command = on_link_command
        self._kesha_last_global: int = 0
        self._kesha_last_user: dict[str, int] = {}

    # ------------------------------------------------------------------
    # Helpers
    # ------------------------------------------------------------------

    async def _emit_companion(self, msg_type: str, payload: dict[str, Any]) -> None:
        if self._on_companion_event is not None:
            await self._on_companion_event(msg_type, payload)

    async def _reply(self, platform: str, text: Optional[str], reply_to_id: Optional[str] = None) -> None:
        """Send chat reply to Streamer.bot — STRICTLY suppressed for platform == 'tiktok' (read-only)."""
        if not text or _SUPPRESS_CHAT_REPLY.get():
            return
        plat = (platform or "").strip().lower()
        if self._on_bot_reply is not None:
            await self._on_bot_reply(plat, text, _CURRENT_REPLY_CMD.get())
        if plat == "tiktok":
            return
        if self._on_chat_reply is not None:
            await self._on_chat_reply(plat, text, reply_to_id)

    async def _load_session(self) -> dict[str, Any]:
        raw = await self.db.get_counter("session_state")
        base = copy.deepcopy(DEFAULT_COUNTERS["session_state"])
        if isinstance(raw, dict):
            base.update(raw)
        return base

    async def _save_session(self, session: dict[str, Any]) -> None:
        await self.db.set_counter("session_state", session)

    async def get_counters_payload(self) -> dict[str, Any]:
        total_fard = int(await self.db.get_counter("total_fard", 0) or 0)
        deaths = int(await self.db.get_counter("nine_challenge_deaths", 0) or 0)
        score_raw = await self.db.get_counter("streamer_chat_score") or {}
        score = {
            "streamer": int(score_raw.get("streamer", 0) or 0),
            "chat": int(score_raw.get("chat", 0) or 0),
            "streamer_label": str(score_raw.get("streamer_label") or "Streamer"),
            "chat_label": str(score_raw.get("chat_label") or "Chat"),
        }
        return {
            "total_fard": total_fard,
            "nine_challenge_deaths": deaths,
            "streamer_chat_score": score,
        }

    async def get_death_cost_state(self) -> dict[str, Any]:
        cfg = await self.db.get_economy_config()
        enabled = bool(cfg.get("death_cost_inflation_enabled", False))
        session = await self._load_session()
        deaths = max(0, int(session.get("death_cost_deaths", 0) or 0))
        if enabled and deaths > 0:
            multiplier = round(DEATH_COST_FACTOR ** deaths, 4)
        else:
            multiplier = 1.0
        if not enabled:
            display = "OFF"
        else:
            mult_str = f"{multiplier:.2f}".rstrip("0").rstrip(".")
            display = f"{mult_str}x"
        return {
            "enabled": enabled,
            "deaths": deaths,
            "multiplier": multiplier,
            "display": display,
        }

    async def reset_death_cost(self) -> dict[str, Any]:
        session = await self._load_session()
        session["death_cost_deaths"] = 0
        await self._save_session(session)
        return await self.get_death_cost_state()

    async def get_session_state(self) -> dict[str, Any]:
        cfg = await self.db.get_economy_config()
        session = await self._load_session()
        debounce_hours = float(cfg.get("reset_debounce_hours", 4.0) or 4.0)
        stream_started_at = int(session.get("stream_started_at", 0) or 0)
        offline_raw = session.get("stream_offline_at")
        stream_offline_at = int(offline_raw) if offline_raw else None
        pending_end = stream_offline_at is not None
        if pending_end and stream_offline_at is not None:
            target_ts = stream_offline_at + int(round(debounce_hours * 3600))
            retry_after_sec: Optional[int] = max(0, target_ts - int(time.time()))
        else:
            retry_after_sec = None

        fard_raw = session.get("fard_used") or {}
        if isinstance(fard_raw, dict):
            fard_used = sorted(str(k) for k, v in fard_raw.items() if v)
        else:
            fard_used = sorted(str(k) for k in fard_raw if k)

        fw_raw = session.get("first_words") or {}
        if isinstance(fw_raw, dict):
            first_words = sorted(str(k) for k, v in fw_raw.items() if v)
        else:
            first_words = sorted(str(k) for k in fw_raw if k)

        return {
            "stream_started_at": stream_started_at,
            "stream_offline_at": stream_offline_at,
            "pending_end": pending_end,
            "retry_after_sec": retry_after_sec,
            "debounce_hours": debounce_hours,
            "fard_used": fard_used,
            "fard_used_count": len(fard_used),
            "first_words": first_words,
            "first_words_count": len(first_words),
        }

    async def clear_session_flag(self, flag: str, username: str) -> tuple[bool, dict[str, Any]]:
        if flag not in ("fard_used", "first_words"):
            raise ValueError(f"Unsupported session flag: {flag!r}")
        ukey = (username or "").strip().lower().lstrip("@")
        session = await self._load_session()
        buckets = [session.setdefault(flag, {})]
        if flag == "first_words":
            buckets.append(session.setdefault("first_words_welcomed", {}))
        removed = False
        for bucket in buckets:
            if isinstance(bucket, dict):
                for k in list(bucket.keys()):
                    if str(k).strip().lower().lstrip("@") == ukey:
                        bucket.pop(k, None)
                        removed = True
        if removed:
            await self._save_session(session)
        return removed, await self.get_session_state()

    async def get_spawn_cost_preview(self) -> dict[str, Any]:
        cfg = await self.db.get_economy_config()
        depth = self._get_current_depth()
        raw_costs = cfg.get("cost_per_monster") or {}
        default_cost = int(cfg.get("default_monster_cost", 100) or 100)
        base: dict[str, int] = {}
        costs: dict[str, int] = {}
        champion: dict[str, int] = {}
        for mob in NATIVE_DEPTH.keys():
            b = max(1, int(raw_costs.get(mob, default_cost)))
            c = compute_spawn_cost(mob, cfg, depth=depth)
            base[mob] = b
            costs[mob] = c
            champion[mob] = c * 2
        return {
            "depth": depth,
            "base": base,
            "costs": costs,
            "champion": champion,
        }

    def _get_current_depth(self) -> Optional[int]:
        snap = self._get_game_snapshot() or {}
        for candidate in (snap.get("depth"), (snap.get("stats") or {}).get("depth")):
            if candidate is not None:
                try:
                    d = int(candidate)
                    if d > 0:
                        return d
                except (TypeError, ValueError):
                    pass
        return None

    def _get_equipped_cursed_count(self) -> int:
        snap = self._get_game_snapshot() or {}
        equipped = snap.get("equipped")
        if not isinstance(equipped, dict):
            return 0
        count = 0
        for slot in VALID_SLOTS:
            item = equipped.get(slot)
            if isinstance(item, dict) and item.get("cursed") and item.get("cursedKnown"):
                count += 1
        return count

    def _has_mimic_tooth(self) -> bool:
        snap = self._get_game_snapshot() or {}
        for bag in snap.get("inventory") or []:
            if not isinstance(bag, dict):
                continue
            for item in bag.get("items") or []:
                if isinstance(item, dict) and str(item.get("name", "")).lower() == "mimictooth":
                    return True
        equipped = snap.get("equipped") or {}
        if isinstance(equipped, dict):
            for val in equipped.values():
                if isinstance(val, dict) and str(val.get("name", "")).lower() == "mimictooth":
                    return True
        return False

    def _ignores_cooldowns(self, username: str, cfg: dict[str, Any]) -> bool:
        key = (username or "").strip().lower()
        return any(str(u).strip().lower() == key for u in (cfg.get("cooldown_bypass_users") or []))

    def _chat_cap_for_user(self, username: str, cfg: dict[str, Any]) -> Optional[int]:
        key = (username or "").strip().lower().lstrip("@")
        for u in cfg.get("chat_cap_exempt_users") or []:
            if str(u).strip().lower().lstrip("@") == key:
                return None
        return max(1, int(cfg.get("chat_point_cap", 1000) or 1000))

    async def get_chat_earn_multiplier(
        self, username: str, is_sub: bool, is_member: bool
    ) -> int:
        """Stack global 2x + Bestiary heat leader 2x + sub/member 2x (up to 8x)."""
        mult = 1
        if await self.promos.is_double_points_active():
            mult *= 2
        if await self.bestiary.is_heat_leader(username):
            mult *= 2
        if is_sub or is_member:
            mult *= 2
        return mult

    async def get_donation_multiplier(
        self, username: str, is_sub: bool, is_member: bool
    ) -> int:
        cfg = await self.db.get_economy_config()
        cap = max(1, int(cfg.get("donation_multiplier_cap", 4) or 4))
        return min(cap, await self.get_chat_earn_multiplier(username, is_sub, is_member))

    async def grant_flat_donor_points(self, username: str, amount: int, platform: str = "twitch") -> int:
        amt = max(0, int(amount))
        if not username or amt <= 0:
            return 0
        existing = await self.db.find_viewer_any_platform(username)
        plat = existing["platform"] if existing else platform
        viewer = await self.db.get_or_create_viewer(plat, username)
        viewer["donor_points"] = int(viewer["donor_points"]) + amt
        await self.db.upsert_viewer(viewer)
        return int(viewer["donor_points"])

    async def _award_chat_points(
        self,
        platform: str,
        username: str,
        to_add: int,
        cfg: dict[str, Any],
        *,
        update_activity: bool = True,
    ) -> tuple[int, bool]:
        """Add chat points respecting cap. Returns (actual_earned, hit_cap)."""
        if to_add <= 0:
            return 0, False
        viewer = await self.db.get_or_create_viewer(platform, username)
        cap = self._chat_cap_for_user(username, cfg)
        cur_chat = int(viewer["chat_points"])
        now = int(time.time())

        if cap is None:
            viewer["chat_points"] = cur_chat + to_add
            if update_activity:
                viewer["last_activity_ts"] = now
            await self.db.upsert_viewer(viewer)
            return to_add, False

        if cur_chat >= cap:
            return 0, True

        actual = min(to_add, cap - cur_chat)
        viewer["chat_points"] = cur_chat + actual
        if update_activity:
            viewer["last_activity_ts"] = now
        await self.db.upsert_viewer(viewer)
        return actual, (viewer["chat_points"] >= cap)

    async def _reserve_points(
        self,
        platform: str,
        username: str,
        command_id: str,
        base_cost: int,
        cfg: dict[str, Any],
        *,
        is_free: bool = False,
        detail: str = "",
    ) -> tuple[Optional[dict[str, Any]], Optional[str]]:
        """Reserve points up-front (chat points first, then donor points)."""
        allowed = cfg.get("command_allowed_roles") or {}
        if allowed.get(command_id, "both") == "disabled":
            return None, "This command is currently disabled."
        if command_id == "ring_of_wealth" and allowed.get("row") == "disabled":
            return None, "This command is currently disabled."

        cost = 0 if is_free else max(0, int(base_cost))
        if cost > 0 and bool(cfg.get("death_cost_inflation_enabled", False)):
            if command_id not in DEATH_COST_EXEMPT_COMMANDS:
                session = await self._load_session()
                deaths = max(0, int(session.get("death_cost_deaths", 0) or 0))
                if deaths > 0:
                    cost = max(1, int(round(cost * (DEATH_COST_FACTOR ** deaths))))

        viewer = await self.db.get_or_create_viewer(platform, username)
        chat_bal = int(viewer["chat_points"])
        donor_bal = int(viewer["donor_points"])
        total = chat_bal + donor_bal

        if total < cost:
            need_txt = f"Need {cost}" + (f" {detail}" if detail else "")
            return None, f"@{username}, Not enough points! {need_txt}, you have {total}."

        chat_used = min(chat_bal, cost)
        donor_used = cost - chat_used
        viewer["chat_points"] = chat_bal - chat_used
        viewer["donor_points"] = donor_bal - donor_used
        viewer["last_activity_ts"] = int(time.time())
        await self.db.upsert_viewer(viewer)
        return {
            "platform": viewer["platform"],
            "username": viewer["username"],
            "cost": cost,
            "chat_used": chat_used,
            "donor_used": donor_used,
            "remaining_total": viewer["chat_points"] + viewer["donor_points"],
        }, None

    async def _refund_points(self, reservation: Optional[dict[str, Any]]) -> None:
        if not reservation or int(reservation.get("cost", 0)) <= 0:
            return
        viewer = await self.db.get_or_create_viewer(
            reservation["platform"], reservation["username"]
        )
        viewer["chat_points"] = int(viewer["chat_points"]) + int(reservation["chat_used"])
        viewer["donor_points"] = int(viewer["donor_points"]) + int(reservation["donor_used"])
        await self.db.upsert_viewer(viewer)

    # ------------------------------------------------------------------
    # Main inbound chat handler
    # ------------------------------------------------------------------

    async def handle_chat_message(self, payload: dict[str, Any]) -> dict[str, Any]:
        """Process an inbound chat_message from Streamer.bot (Twitch/YouTube) or TikTokLiveBridge (TikTok)."""
        platform = str(payload.get("platform") or "twitch").strip().lower()
        username = str(payload.get("display_name") or payload.get("username") or "").strip()
        raw_message = str(payload.get("message") or "").strip()
        is_first_words = bool(payload.get("is_first_words", False))
        is_mod = bool(payload.get("is_mod", False))
        is_broadcaster = bool(payload.get("is_broadcaster", False))
        is_sub = bool(payload.get("is_subscriber") or payload.get("is_subscribed") or payload.get("is_member"))
        reply_to_id = payload.get("message_id")

        if not username or username.lower() == self.bot_username:
            return {"ok": True, "ignored": True}

        cfg = await self.db.get_economy_config()
        session = await self._load_session()
        ukey = username.lower()
        now = int(time.time())

        if is_sub:
            session.setdefault("members", {})[ukey] = True

        # First words check (bonus and welcome toast/SFX tracked independently
        # because YouTubeMessage often arrives ~25ms before YouTubeFirstWords).
        first_words_map = session.setdefault("first_words", {})
        welcomed_map = session.setdefault("first_words_welcomed", {})
        award_first_words = not first_words_map.get(ukey)
        emit_welcome = is_first_words and not welcomed_map.get(ukey)
        session_dirty = False
        if award_first_words:
            first_words_map[ukey] = True
            session_dirty = True
        if emit_welcome:
            welcomed_map[ukey] = True
            session_dirty = True
        if session_dirty:
            await self._save_session(session)
        if award_first_words:
            fw_base = int(cfg.get("first_words_bonus", 50) or 0)
            if fw_base > 0:
                mult = await self.get_chat_earn_multiplier(username, is_sub, False)
                await self._award_chat_points(platform, username, fw_base * mult, cfg, update_activity=False)
        if emit_welcome:
            await self._emit_companion(
                "welcome_toast",
                {
                    "kind": "first_words",
                    "platform": platform,
                    "username": username,
                    "ttl_sec": 7.0,
                },
            )
            await self._emit_companion(
                "play_sfx", {"sound_id": "welcome", "volume_scale": 1.0, "force": False}
            )

        cmd, args = parse_chat_command(raw_message)
        if cmd is None:
            # Passive chat message earn with cooldown
            viewer = await self.db.get_or_create_viewer(platform, username)
            cooldown = int(cfg.get("chat_cooldown_sec", 20) or 0)
            last_ts = int(viewer.get("last_activity_ts", 0) or 0)
            if not self._ignores_cooldowns(username, cfg) and last_ts and (now - last_ts) < cooldown:
                return {"ok": True, "command": None, "earned": 0}
            base = int(cfg.get("points_per_message", 5) or 0)
            mult = await self.get_chat_earn_multiplier(username, is_sub, False)
            earned, _ = await self._award_chat_points(platform, username, base * mult, cfg)
            return {"ok": True, "command": None, "earned": earned}

        # Normalize aliases
        if cmd == "2x":
            cmd = "doublepoints"
        elif cmd == "hero":
            cmd = "name"

        # Route commands
        token = _SUPPRESS_CHAT_REPLY.set(bool(payload.get("suppress_reply", False)))
        cmd_token = _CURRENT_REPLY_CMD.set(cmd)
        try:
            result = await self._dispatch_command(
                cmd=cmd,
                args=args,
                platform=platform,
                username=username,
                is_sub=is_sub,
                is_mod=is_mod,
                is_broadcaster=is_broadcaster,
                reply_to_id=reply_to_id,
                cfg=cfg,
            )
        finally:
            _CURRENT_REPLY_CMD.reset(cmd_token)
            _SUPPRESS_CHAT_REPLY.reset(token)
        skipped = result.get("skipped")
        audit_payload: dict[str, Any] = {"cmd": cmd, "args": args, "ok": result.get("ok", True)}
        if skipped:
            audit_payload["skipped"] = skipped
        summary = str(
            result.get("reply")
            or result.get("status")
            or (f"!{cmd} (skipped: {skipped})" if skipped else f"!{cmd}")
        )
        await self.db.append_audit(
            category="command",
            source=platform,
            event_type=f"!{cmd}",
            platform=platform,
            username=username,
            summary=summary,
            payload=audit_payload,
        )
        return result

    async def _dispatch_command(
        self,
        *,
        cmd: str,
        args: list[str],
        platform: str,
        username: str,
        is_sub: bool,
        is_mod: bool,
        is_broadcaster: bool,
        reply_to_id: Optional[str],
        cfg: dict[str, Any],
    ) -> dict[str, Any]:
        if cmd == "link":
            if not args:
                reply = f"@{username} Usage: !link <code> (click Link in your Play Along game client to get a code)"
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": "link", "reply": reply}
            if self._on_link_command is None:
                reply = f"@{username} Account linking is currently unavailable."
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": "link", "reply": reply}
            res = await self._on_link_command(
                code=args[0],
                username=username,
                platform=platform,
                is_sub=is_sub,
                is_member=is_sub,
            )
            reply = str(res.get("message") or "")
            await self._reply(platform, reply, reply_to_id)
            return {"ok": bool(res.get("ok")), "command": "link", "reply": reply}

        # --- Balance / Economy queries ---
        if cmd == "points":
            viewer = await self.db.get_or_create_viewer(platform, username)
            cap = self._chat_cap_for_user(username, cfg)
            cap_str = f"/{cap}" if cap is not None else ""
            bstats = await self.bestiary.get_user_stats(username)
            reply = (
                f"@{username} Chat: {viewer['chat_points']}{cap_str} | "
                f"Donor: {viewer['donor_points']} | "
                f"Bestiary: sprint {bstats['sprint_xp']} XP, heat {bstats['heat_xp']} XP"
            )
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "points", "reply": reply}

        if cmd == "bank":
            return await self._handle_bank(platform, username, args, reply_to_id, cfg)

        if cmd in ("toppoints", "leaderboard"):
            top = await self.db.top_donor_viewers(3)
            if not top:
                reply = "No donor points saved yet!"
            else:
                parts = [f"#{i} {r['username']} ({r['donor_points']})" for i, r in enumerate(top, 1)]
                reply = "Top Donor Points: " + " | ".join(parts)
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "toppoints", "reply": reply}

        if cmd == "givepoints":
            return await self._handle_givepoints(platform, username, args, reply_to_id, cfg)

        if cmd in ("economy", "reminder"):
            cap = int(cfg.get("chat_point_cap", 1000))
            ppm = int(cfg.get("points_per_message", 5))
            cd = int(cfg.get("chat_cooldown_sec", 20))
            pct = int(round(float(cfg.get("bank_ratio_manual", 0.1)) * 100))
            reply = f"Earn {ppm} pts/msg ({cd}s cd), chat cap {cap}. Use !bank to save {pct}% as permanent donor pts!"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "economy", "reply": reply}

        if cmd in ("help", "commands"):
            cap = int(cfg.get("chat_point_cap", 1000))
            reply = f"Commands: {self.commands_doc_url} (Chat cap {cap}, use !bank to save donor pts, !summon for Bestiary)"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "help", "reply": reply}

        # --- Free fun & Bestiary commands ---
        if cmd == "fard":
            return await self._handle_fard(platform, username, is_sub, reply_to_id)

        if cmd == "summon":
            return await self._handle_summon(platform, username, args, reply_to_id, cfg)

        if cmd in ("bestiary", "summonlevel"):
            hud = await self.bestiary.get_hud_payload()
            bstats = await self.bestiary.get_user_stats(username)
            unlocked = ", ".join(hud.get("unlocked_monsters") or [])
            reply = (
                f"Bestiary Lv {hud['level']} ({hud['zone']}) {hud['bar_xp']}/{hud['bar_threshold']} XP | "
                f"Unlocked: {unlocked} | @{username}: sprint {bstats['sprint_xp']} XP, heat {bstats['heat_xp']} XP"
            )
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "bestiary", "reply": reply}

        if cmd == "topsummoner":
            st = await self.bestiary.get_sprint_standing(username)
            if st["leader"]:
                gap_txt = f" (+{st['gap']} lead)" if st["gap"] > 0 else ""
                reply = f"Bestiary Sprint Leader: {st['leader']} ({st['leader_xp']} XP{gap_txt})"
            else:
                reply = "No Bestiary Sprint leader yet! Use !summon to start the race."
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "topsummoner", "reply": reply}

        if cmd == "sprint":
            st = await self.bestiary.get_sprint_standing(username)
            leader_txt = (
                f"Leader: {st['leader']} ({st['leader_xp']} XP)"
                if st["leader"]
                else "No sprint leader yet"
            )
            if st["crowned"]:
                you_txt = f"@{username} already crowned this stream ({st['your_xp']} XP)"
            elif st["rank"]:
                you_txt = f"@{username} #{st['rank']} ({st['your_xp']} XP)"
            else:
                you_txt = f"@{username} {st['your_xp']} XP"
            reply = f"{leader_txt} | {you_txt}"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "sprint", "reply": reply}

        if cmd in ("heat", "hot"):
            leader, xp = await self.bestiary.get_heat_leader()
            bstats = await self.bestiary.get_user_stats(username)
            if leader and xp > 0:
                reply = f"Heat Leader (2x pts): {leader} ({xp} XP) | @{username}: {bstats['heat_xp']} XP"
            else:
                reply = f"No Heat leader yet! Use !summon to claim 2x point gains. (@{username}: 0 XP)"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "heat", "reply": reply}

        if cmd == "summonhall":
            hud = await self.bestiary.get_hud_payload()
            hall = hud.get("hall_of_fame") or []
            if not hall:
                reply = "Bestiary Hall of Fame is empty this stream."
            else:
                parts = [f"Lv{h['level']} {h['zone']}: {h['user'] or 'None'} ({h['xp']} XP)" for h in hall]
                reply = "Bestiary Hall of Fame: " + " | ".join(parts)
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "summonhall", "reply": reply}

        if cmd == "mysummons":
            bstats = await self.bestiary.get_user_stats(username)
            reply = (
                f"@{username} Summons this stream: {bstats['session_summons']} | "
                f"Sprint: {bstats['sprint_xp']} XP | Heat: {bstats['heat_xp']} XP"
            )
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "mysummons", "reply": reply}

        # --- Stream info & fun commands (folded from Streamer.bot into Hub 2.0) ---
        if cmd == "kesha":
            now = int(time.time())
            ukey = username.lower()
            if not self._ignores_cooldowns(username, cfg):
                if (now - self._kesha_last_global) < KESHA_GLOBAL_COOLDOWN_SEC:
                    return {"ok": True, "command": "kesha", "skipped": "global_cooldown"}
                if (now - self._kesha_last_user.get(ukey, 0)) < KESHA_USER_COOLDOWN_SEC:
                    return {"ok": True, "command": "kesha", "skipped": "user_cooldown"}
            self._kesha_last_global = now
            self._kesha_last_user[ukey] = now
            await self._emit_companion(
                "play_sfx", {"sound_id": "teleport", "volume_scale": 1.0, "force": False}
            )
            await self._emit_companion(
                "tip_toast",
                {"title": "KESHA!", "subtitle": f"Triggered by {username}", "ttl_sec": 3.0},
            )
            return {"ok": True, "command": "kesha", "status": "triggered"}

        if cmd in ("mimic", "tooth"):
            has_tooth = self._has_mimic_tooth()
            if has_tooth:
                await self._emit_companion(
                    "play_sfx", {"sound_id": "teleport", "volume_scale": 1.0, "force": False}
                )
                reply = "Mimic Tooth is active in this run!"
            else:
                reply = "No Mimic Tooth in this run."
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "mimic", "has_mimic_tooth": has_tooth, "reply": reply}

        if cmd == "seed":
            snap = self._get_game_snapshot() or {}
            seed = str(snap.get("seed") or "Unknown")
            reply = f"Current dungeon seed: {seed}"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "seed", "reply": reply}

        if cmd in ("challenge", "challenges"):
            snap = self._get_game_snapshot() or {}
            raw = [str(c) for c in (snap.get("challenges") or []) if c]
            if len(raw) == 9:
                txt = "All Challenges Active (9 Challenges)"
            elif raw:
                txt = ", ".join(raw)
            else:
                txt = "None"
            reply = f"Active challenges: {txt}"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "challenge", "reply": reply}

        if cmd in ("pact", "pacts"):
            snap = self._get_game_snapshot() or {}
            raw = [str(p) for p in (snap.get("pacts") or []) if p]
            if len(raw) == PACT_TOTAL:
                txt = f"All Pacts Active ({PACT_TOTAL} Pacts)"
            elif raw:
                txt = ", ".join(raw)
            else:
                txt = "None"
            reply = f"Active pacts: {txt}"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "pact", "reply": reply}

        if cmd == "catchup":
            return await self._handle_catchup(platform, reply_to_id, cfg)

        if cmd == "name":
            raw_name = " ".join(args).strip()
            ok, detail = await self.hero_name.submit_name(username, raw_name)
            if ok:
                return {"ok": True, "command": "name", "name": detail}
            reply = f"@{username}, invalid hero name (1-12 chars, letters/numbers/spaces/'/- only, no blocked words)."
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": "name", "reason": detail, "reply": reply}

        if cmd == "doublepoints":
            if not (is_broadcaster or is_mod):
                reply = "Only the streamer or mods can start !doublepoints."
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": "doublepoints", "reply": reply}
            try:
                mins = int(args[0]) if args else 0
            except ValueError:
                mins = 0
            if mins < 1 or mins > 120:
                reply = "Usage: !doublepoints <1-120>"
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": "doublepoints", "reply": reply}
            await self.promos.start_double_points(mins)
            reply = f"2x Points activated for {mins} minutes!"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "doublepoints", "minutes": mins, "reply": reply}

        # --- Paid in-game spend commands ---
        if cmd in ("spawn", "champion", "gold", "curse", "wand") or cmd in SIMPLE_SPEND_COMMANDS:
            return await self._handle_spend_command(
                cmd=cmd,
                args=args,
                platform=platform,
                username=username,
                reply_to_id=reply_to_id,
                cfg=cfg,
            )

        return {"ok": True, "command": cmd, "ignored": True}

    async def _handle_bank(
        self,
        platform: str,
        username: str,
        args: list[str],
        reply_to_id: Optional[str],
        cfg: dict[str, Any],
    ) -> dict[str, Any]:
        viewer = await self.db.get_or_create_viewer(platform, username)
        chat_bal = int(viewer["chat_points"])
        ratio = float(cfg.get("bank_ratio_manual", 0.10))
        arg = args[0].strip().lower() if args else "all"
        if arg == "all":
            amount = chat_bal
        else:
            try:
                amount = int(arg)
            except ValueError:
                reply = f"@{username} Usage: !bank [all|<amount>] (you have {chat_bal} chat pts)"
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": "bank", "reply": reply}
        if amount < 1 or amount > chat_bal:
            reply = f"@{username} Cannot bank {amount}; you have {chat_bal} chat pts."
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": "bank", "reply": reply}
        donor_gain = int(amount * ratio)
        viewer["chat_points"] = chat_bal - amount
        viewer["donor_points"] = int(viewer["donor_points"]) + donor_gain
        await self.db.upsert_viewer(viewer)
        reply = f"@{username} banked {amount} chat pts -> +{donor_gain} donor pts (Donor total: {viewer['donor_points']})."
        await self._reply(platform, reply, reply_to_id)
        return {"ok": True, "command": "bank", "amount": amount, "donor_gain": donor_gain, "reply": reply}

    async def _handle_givepoints(
        self,
        platform: str,
        username: str,
        args: list[str],
        reply_to_id: Optional[str],
        cfg: dict[str, Any],
    ) -> dict[str, Any]:
        if len(args) < 2:
            reply = f"@{username} Usage: !givepoints <amount> <username>"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": "givepoints", "reply": reply}
        try:
            amount = int(args[0])
        except ValueError:
            amount = 0
        target_name = args[1].strip().lstrip("@")
        if amount < 1 or not target_name or target_name.lower() == username.lower():
            reply = f"@{username} Usage: !givepoints <amount> <other_user>"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": "givepoints", "reply": reply}

        sender = await self.db.get_or_create_viewer(platform, username)
        total = int(sender["chat_points"]) + int(sender["donor_points"])
        if total < amount:
            reply = f"@{username} Not enough points to give {amount} (you have {total})."
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": "givepoints", "reply": reply}

        existing_target = await self.db.find_viewer_any_platform(target_name)
        target_plat = existing_target["platform"] if existing_target else platform
        target = await self.db.get_or_create_viewer(target_plat, target_name)

        cap = self._chat_cap_for_user(target_name, cfg)
        room = (cap - int(target["chat_points"])) if cap is not None else amount
        if room <= 0:
            reply = f"@{username} {target_name} is already at the chat cap ({cap})."
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": "givepoints", "reply": reply}

        # Deduct full requested amount (or room if capped — v1 capped overflow is not awarded)
        chat_used = min(int(sender["chat_points"]), amount)
        donor_used = amount - chat_used
        sender["chat_points"] = int(sender["chat_points"]) - chat_used
        sender["donor_points"] = int(sender["donor_points"]) - donor_used
        await self.db.upsert_viewer(sender)

        awarded = min(amount, room)
        target["chat_points"] = int(target["chat_points"]) + awarded
        await self.db.upsert_viewer(target)

        reply = f"@{username} gave {awarded} pts to {target['username']}!"
        await self._reply(platform, reply, reply_to_id)
        return {"ok": True, "command": "givepoints", "awarded": awarded, "reply": reply}

    async def _handle_fard(
        self,
        platform: str,
        username: str,
        is_sub: bool,
        reply_to_id: Optional[str],
    ) -> dict[str, Any]:
        session = await self._load_session()
        used = session.setdefault("fard_used", {})
        ukey = username.lower()
        if used.get(ukey):
            reply = f"@{username} you already used your !fard this stream!"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": True, "command": "fard", "skipped": "already_used", "reply": reply}

        used[ukey] = True
        await self._save_session(session)

        extend_min = 6 if is_sub else 3
        await self.promos.extend_double_points(extend_min * 60)

        total_fard = int(await self.db.get_counter("total_fard", 0) or 0) + 1
        await self.db.set_counter("total_fard", total_fard)
        await self._emit_companion("play_sfx", {"sound_id": "fard", "volume_scale": 1.0, "force": False})
        await self._emit_companion("counters_update", await self.get_counters_payload())

        reply = f"@{username} farded! Global 2x points extended +{extend_min} min! (Total fards: {total_fard})"
        await self._reply(platform, reply, reply_to_id)
        return {
            "ok": True,
            "command": "fard",
            "extend_minutes": extend_min,
            "total_fard": total_fard,
            "reply": reply,
        }

    async def _handle_summon(
        self,
        platform: str,
        username: str,
        args: list[str],
        reply_to_id: Optional[str],
        cfg: dict[str, Any],
    ) -> dict[str, Any]:
        session = await self._load_session()
        summon_last = session.setdefault("summon_last", {})
        ukey = username.lower()
        now = int(time.time())
        last = int(summon_last.get(ukey, 0) or 0)
        if not self._ignores_cooldowns(username, cfg) and last and (now - last) < SUMMON_COOLDOWN_SEC:
            return {"ok": True, "command": "summon", "skipped": "cooldown"}

        monster_arg = args[0] if args else ""
        monster, err = await self.bestiary.resolve_monster(monster_arg)
        if err or not monster:
            await self._reply(platform, err or "Summon failed.", reply_to_id)
            return {"ok": False, "command": "summon", "reply": err}

        res = await self.bestiary.apply_summon(username, monster, platform=platform)
        if not res.get("ok"):
            err_msg = str(res.get("error") or "Summon failed.")
            await self._reply(platform, err_msg, reply_to_id)
            return {"ok": False, "command": "summon", "reply": err_msg}

        summon_last[ukey] = now
        await self._save_session(session)
        await self.db.append_audit(
            category="summon",
            source=platform,
            event_type="summon",
            platform=platform,
            username=username,
            summary=f"!summon {monster}",
            payload={"monster": monster, "xp": res.get("bar_xp_added", res.get("xp", 0))},
        )

        # Routine summons are silent in chat; announce level-ups, Halls loops, or Shatter Events
        parts: list[str] = []
        lu = res.get("level_up_info")
        if lu:
            winner = lu.get("winner") or "No one"
            purse = int(lu.get("donor_reward") or 0)
            purse_txt = f" (+{purse} donor pts)" if purse > 0 else ""
            if lu.get("reason") == "halls_loop":
                parts.append(f"Bestiary Halls loop! Sprint crown: {winner}{purse_txt}!")
            else:
                parts.append(
                    f"Bestiary Lv {lu['to_level']} ({lu['to_zone']}) unlocked! Sprint crown: {winner}{purse_txt}!"
                )
        for ev in res.get("shatter_events") or []:
            side = f" + {ev['sidecar_label']}" if ev.get("sidecar_label") else ""
            parts.append(f"SHATTER EVENT ({ev['duration_sec']}s FREE): !spawn {ev['monster']}{side}!")

        reply = " ".join(parts).strip() or None
        await self._reply(platform, reply, reply_to_id)
        return {"ok": True, "command": "summon", "monster": monster, "reply": reply, "bestiary": res}

    async def _handle_catchup(
        self, platform: str, reply_to_id: Optional[str], cfg: dict[str, Any]
    ) -> dict[str, Any]:
        c_cfg = cfg.get("play_along_catchup") or {}
        snap = self._get_game_snapshot() or {}
        stats = snap.get("stats") if isinstance(snap.get("stats"), dict) else {}
        boss = str(stats.get("play_along_last_boss") or "").strip().lower()
        if not boss:
            depth = self._get_current_depth() or 0
            if depth >= 21:
                boss = "king"
            elif depth >= 16:
                boss = "dm300"
            elif depth >= 11:
                boss = "tengu"
            elif depth >= 6:
                boss = "goo"
        labels = {"goo": "Goo", "tengu": "Tengu", "dm300": "DM-300", "king": "Dwarf King"}
        if not c_cfg.get("enabled", True) or boss not in labels:
            reply = "Catch-up is off until a region boss is down."
        else:
            row = c_cfg.get(boss) if isinstance(c_cfg.get(boss), dict) else {}
            reply = (
                f"Catch-up after {labels[boss]}: floor {row.get('spawn_floor')}, "
                f"lvl {row.get('level')}, STR {row.get('str')}, {row.get('sou')} SoU, "
                f"tier {row.get('weapon_tier')}/{row.get('armor_tier')}."
            )
        await self._reply(platform, reply, reply_to_id)
        return {"ok": True, "command": "catchup", "reply": reply}

    async def _handle_spend_command(
        self,
        *,
        cmd: str,
        args: list[str],
        platform: str,
        username: str,
        reply_to_id: Optional[str],
        cfg: dict[str, Any],
    ) -> dict[str, Any]:
        if not await self.promos.get_spend_enabled():
            reply = f"@{username} Spending is currently paused!"
            await self.db.append_audit(
                category="failed",
                source=platform,
                event_type=f"!{cmd}",
                platform=platform,
                username=username,
                summary=reply,
                payload={
                    "command": cmd,
                    "monster": None,
                    "cost": 0,
                    "chat_used": 0,
                    "donor_used": 0,
                    "is_free": False,
                    "refunded": True,
                    "error": "spend_disabled",
                },
            )
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": cmd, "error": "spend_disabled", "reply": reply}

        depth = self._get_current_depth()
        game_cmd = cmd
        game_params: dict[str, Any] = {"username": username}
        cost_key = ""
        base_cost = 0
        monster_slug: Optional[str] = None
        pending_text = f"Running !{cmd}..."

        if cmd in ("spawn", "champion"):
            if not args:
                reply = f"@{username} Usage: !{cmd} <monster>"
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": cmd, "reply": reply}
            monster_slug = args[0].strip().lower()
            if monster_slug not in VALID_MONSTERS:
                reply = f"@{username} Unknown monster '{monster_slug}'."
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": cmd, "reply": reply}
            cost_key = f"cost_per_monster.{monster_slug}"
            spawn_cost = compute_spawn_cost(monster_slug, cfg, depth=depth)
            base_cost = spawn_cost * 2 if cmd == "champion" else spawn_cost
            game_params["monster"] = monster_slug
            pending_text = f"Spawning {'champion ' if cmd == 'champion' else ''}{monster_slug}..."

        elif cmd == "gold":
            try:
                amount = int(args[0]) if args else 5
            except ValueError:
                amount = 0
            if amount < 1 or amount > 100:
                reply = f"@{username} Usage: !gold <1-100>"
                await self._reply(platform, reply, reply_to_id)
                return {"ok": False, "command": "gold", "reply": reply}
            cost_key = "cost_per_gold"
            base_cost = int(cfg.get("cost_per_gold", 5)) * amount
            game_params["amount"] = amount
            pending_text = f"Dropping {amount} gold..."

        elif cmd == "curse":
            cost_key = "cost_per_curse"
            cursed_n = self._get_equipped_cursed_count()
            base_cost = int(cfg.get("cost_per_curse", 100)) * (2 ** cursed_n)
            game_params["slot"] = ""
            game_params["class_kit_curse_duration_turns"] = int(
                cfg.get("curse_class_kit_duration_turns", 100) or 100
            )
            pending_text = "Cursing an equipped item..."

        elif cmd == "wand":
            cost_key = "cost_per_wand"
            base_cost = int(cfg.get("cost_per_wand", 75))
            tier_val = -1
            if args and args[0].lower() in WAND_TIER_MAP:
                tier_val = WAND_TIER_MAP[args[0].lower()]
            game_params["tier"] = tier_val
            pending_text = "Triggering cursed wand..."

        else:
            game_cmd, cost_key, label = SIMPLE_SPEND_COMMANDS[cmd]
            base_cost = int(cfg.get(cost_key, 50))
            pending_text = f"Triggering {label}..."

        is_free = await self.promos.is_cost_free(cost_key)
        reservation, err = await self._reserve_points(
            platform, username, game_cmd, base_cost, cfg, is_free=is_free
        )
        if err or reservation is None:
            await self.db.append_audit(
                category="failed",
                source=platform,
                event_type=f"!{cmd}",
                platform=platform,
                username=username,
                summary=str(err or "Spend failed"),
                payload={
                    "command": game_cmd,
                    "monster": monster_slug,
                    "cost": 0,
                    "chat_used": 0,
                    "donor_used": 0,
                    "is_free": is_free,
                    "refunded": True,
                    "error": str(err or "Spend failed"),
                },
            )
            await self._reply(platform, err, reply_to_id)
            return {"ok": False, "command": cmd, "error": err, "reply": err}

        request_id = f"req-{uuid.uuid4().hex[:8]}"
        await self._emit_companion(
            "command_pending",
            {
                "request_id": request_id,
                "command": game_cmd,
                "args": args,
                "monster": monster_slug,
                "username": username,
                "platform": platform,
                "cost_charged": reservation["cost"],
                "is_free": is_free,
                "text": pending_text,
            },
        )

        # Dispatch to Game WS
        if self._send_game_command is None:
            game_res: dict[str, Any] = {"success": False, "error": "Game bridge unavailable"}
        else:
            game_res = await self._send_game_command(game_cmd, {"request_id": request_id, **game_params})

        success = bool(game_res.get("success", False))
        if not success:
            await self._refund_points(reservation)
            viewer_after = await self.db.get_or_create_viewer(platform, username)
            rem = int(viewer_after["chat_points"]) + int(viewer_after["donor_points"])
            err_text = str(game_res.get("error") or "Game command failed (points refunded).")
            logger.warning(
                "Game spend failed/auto-refunded (%s by %s on %s, cost=%s): %s",
                game_cmd,
                username,
                platform,
                reservation["cost"],
                err_text,
            )
            result_payload = {
                "request_id": request_id,
                "result_type": str(game_res.get("type") or f"{game_cmd}_result"),
                "command": game_cmd,
                "success": False,
                "error": err_text,
                "username": username,
                "platform": platform,
                "points_remaining": rem,
                "is_free": is_free,
                "monster": monster_slug,
            }
            await self._emit_companion("command_result", result_payload)
            await self.db.append_audit(
                category="failed",
                source=platform,
                event_type=f"!{cmd}",
                platform=platform,
                username=username,
                summary=f"!{cmd} failed (auto-refunded): {err_text}",
                payload={
                    "command": game_cmd,
                    "monster": monster_slug,
                    "cost": reservation["cost"],
                    "chat_used": reservation["chat_used"],
                    "donor_used": reservation["donor_used"],
                    "is_free": is_free,
                    "refunded": True,
                    "auto_refunded": True,
                    "error": err_text,
                },
            )
            reply = f"@{username} {err_text}"
            await self._reply(platform, reply, reply_to_id)
            return {"ok": False, "command": cmd, "error": err_text, "reply": reply, "result": result_payload}

        # Confirmed spend! Add Bestiary bar XP (paid cost only; free promos add 0)
        if reservation["cost"] > 0:
            await self.bestiary.apply_paid_spend_bar_xp(username, reservation["cost"])

        rem = int(reservation["remaining_total"])
        result_payload = {
            "request_id": request_id,
            "result_type": str(game_res.get("type") or f"{game_cmd}_result"),
            "command": game_cmd,
            "success": True,
            "error": None,
            "username": username,
            "platform": platform,
            "points_remaining": rem,
            "is_free": is_free,
            "monster": game_res.get("monster") or monster_slug,
            "scroll_name": game_res.get("scroll_name"),
            "gas_name": game_res.get("gas_name"),
            "item_name": game_res.get("item_name"),
            "original_item_name": game_res.get("original_item_name"),
            "buff_name": game_res.get("buff_name"),
            "debuff_name": game_res.get("debuff_name"),
            "trap_name": game_res.get("trap_name"),
            "plant_name": game_res.get("plant_name"),
            "bomb_name": game_res.get("bomb_name"),
            "ally_name": game_res.get("ally_name"),
            "ward_name": game_res.get("ward_name"),
            "mob_name": game_res.get("mob_name"),
            "effect_name": game_res.get("effect_name"),
            "rarity": game_res.get("rarity"),
            "detail": game_res.get("detail"),
            "temporary": bool(game_res.get("temporary", False)),
            "duration_turns": int(game_res.get("duration_turns", 0) or 0),
        }
        await self._emit_companion("command_result", result_payload)

        cost_note = "FREE!" if is_free else f"{rem} pts left"
        reply = self._format_spend_success(username, game_cmd, result_payload, cost_note)
        await self.db.append_audit(
            category="spend",
            source=platform,
            event_type=f"!{cmd}",
            platform=platform,
            username=username,
            summary=reply,
            payload={
                "command": game_cmd,
                "monster": result_payload.get("monster") or monster_slug,
                "cost": reservation["cost"],
                "chat_used": reservation["chat_used"],
                "donor_used": reservation["donor_used"],
                "is_free": is_free,
                "refunded": False,
            },
        )
        await self._reply(platform, reply, reply_to_id)
        return {"ok": True, "command": cmd, "reply": reply, "result": result_payload}

    def _format_spend_success(
        self, username: str, game_cmd: str, res: dict[str, Any], cost_note: str
    ) -> str:
        if game_cmd == "spawn":
            return f"@{username} spawned a {res.get('monster') or 'monster'}! ({cost_note})"
        if game_cmd == "champion":
            return f"@{username} spawned a Champion {res.get('monster') or 'monster'}! ({cost_note})"
        if game_cmd == "scroll":
            return f"@{username} triggered {res.get('scroll_name') or 'a random scroll'}! ({cost_note})"
        if game_cmd == "gas":
            return f"@{username} released {res.get('gas_name') or 'random gas'}! ({cost_note})"
        if game_cmd == "curse":
            return f"@{username} cursed {res.get('item_name') or 'an item'}! ({cost_note})"
        if game_cmd == "wand":
            return f"@{username} triggered cursed wand ({res.get('effect_name') or 'effect'})! ({cost_note})"
        detail = (
            res.get("detail")
            or res.get("item_name")
            or res.get("buff_name")
            or res.get("debuff_name")
            or res.get("trap_name")
            or res.get("plant_name")
            or res.get("bomb_name")
            or res.get("ally_name")
            or res.get("ward_name")
            or res.get("mob_name")
        )
        if detail:
            return f"@{username} used !{game_cmd}: {detail}! ({cost_note})"
        return f"@{username} used !{game_cmd}! ({cost_note})"

    # ------------------------------------------------------------------
    # Community events, passive earn, stream lifecycle, game events
    # ------------------------------------------------------------------

    async def handle_community_event(self, payload: dict[str, Any]) -> dict[str, Any]:
        platform = str(payload.get("platform") or "twitch").strip().lower()
        kind = str(payload.get("kind") or "follow").strip().lower()
        username = str(payload.get("username") or "").strip()
        if not username:
            return {"ok": True, "ignored": True}

        if kind in ("follow", "youtube_subscriber", "tiktok_follow"):
            await self._emit_companion(
                "welcome_toast",
                {
                    "kind": kind,
                    "platform": platform,
                    "username": username,
                    "ttl_sec": 7.0,
                },
            )
            await self._emit_companion(
                "play_sfx", {"sound_id": "welcome", "volume_scale": 1.0, "force": False}
            )
        elif kind == "channel_points":
            reward_title = str(payload.get("reward_title") or "").strip()
            if "donor" in reward_title.lower() or "points" in reward_title.lower():
                await self.grant_flat_donor_points(username, 50, platform=platform)
                await self._reply(
                    platform, f"@{username} redeemed '{reward_title}' -> +50 donor points!"
                )

        await self.db.append_audit(
            category="community",
            source=platform,
            event_type=kind,
            platform=platform,
            username=username,
            summary=f"{username} {kind}",
            payload=payload,
        )
        return {"ok": True, "kind": kind, "username": username}

    async def handle_passive_earn_batch(self, payload: dict[str, Any]) -> dict[str, Any]:
        platform = str(payload.get("platform") or "twitch").strip().lower()
        usernames = payload.get("usernames") or []
        cfg = await self.db.get_economy_config()
        base = int(cfg.get("points_per_message", 5) or 0)
        cooldown = int(cfg.get("passive_cooldown_sec", 20) or 0)
        now = int(time.time())
        awarded_users = 0
        for raw_u in usernames:
            u = str(raw_u or "").strip()
            if not u or u.lower() == self.bot_username:
                continue
            viewer = await self.db.get_or_create_viewer(platform, u)
            last_ts = int(viewer.get("last_activity_ts", 0) or 0)
            if not self._ignores_cooldowns(u, cfg) and last_ts and (now - last_ts) < cooldown:
                continue
            mult = await self.get_chat_earn_multiplier(u, False, False)
            earned, _ = await self._award_chat_points(platform, u, base * mult, cfg)
            if earned > 0:
                awarded_users += 1
        return {"ok": True, "awarded_users": awarded_users}

    async def handle_stream_lifecycle(self, payload: dict[str, Any]) -> dict[str, Any]:
        state_val = str(payload.get("state") or "").strip().lower()
        if state_val == "online":
            session = copy.deepcopy(DEFAULT_COUNTERS["session_state"])
            session["stream_started_at"] = int(time.time())
            await self._save_session(session)
            await self.bestiary.reset_session()
            await self.hero_name.clear_session_winners()
            return {"ok": True, "state": "online", "reset": True}
        if state_val == "offline":
            session = await self._load_session()
            if not session.get("stream_offline_at"):
                session["stream_offline_at"] = int(time.time())
                await self._save_session(session)
            return {"ok": True, "state": "offline", "scheduled_at": session["stream_offline_at"]}
        return {"ok": False, "error": f"Unknown stream_lifecycle state: {state_val!r}"}

    async def execute_session_end_autobank(self) -> dict[str, Any]:
        """Auto-bank remaining chat points into donor points and zero chat balances."""
        cfg = await self.db.get_economy_config()
        auto_reg = float(cfg.get("bank_ratio_auto", 0.05))
        auto_mem = float(cfg.get("bank_ratio_auto_member", 0.10))
        session = await self._load_session()
        members = session.get("members") or {}
        viewers = await self.db.all_viewers()
        affected = 0
        donor_awarded = 0
        for v in viewers:
            if self._chat_cap_for_user(v["username_lower"], cfg) is None:
                continue
            c = int(v["chat_points"])
            if c <= 0:
                continue
            ratio = auto_mem if members.get(v["username_lower"]) else auto_reg
            gain = int(c * ratio)
            v["chat_points"] = 0
            v["donor_points"] = int(v["donor_points"]) + gain
            await self.db.upsert_viewer(v)
            affected += 1
            donor_awarded += gain
        session["stream_offline_at"] = None
        session["members"] = {}
        await self._save_session(session)
        return {"ok": True, "users_affected": affected, "donor_pts_awarded": donor_awarded}

    async def handle_game_event(self, event_type: str, payload: dict[str, Any]) -> dict[str, Any]:
        """Handle gameplay events from Game WS (`hero_died`, `boss_slain`)."""
        ev = (event_type or "").strip().lower()
        snap = self._get_game_snapshot() or {}
        if ev == "hero_died":
            challenges = payload.get("challenges")
            if challenges is None:
                challenges = snap.get("challenges") or []
            nine_chal = len(challenges) >= 9 or bool(payload.get("nine_challenge", False))
            deaths = int(await self.db.get_counter("nine_challenge_deaths", 0) or 0)
            if nine_chal:
                deaths += 1
                await self.db.set_counter("nine_challenge_deaths", deaths)
            session = await self._load_session()
            session["death_cost_deaths"] = int(session.get("death_cost_deaths", 0) or 0) + 1
            session["hero_name_goo_polled"] = False
            await self._save_session(session)
            counters = await self.get_counters_payload()
            await self._emit_companion("counters_update", counters)
            await self.db.append_audit(
                category="game",
                source="game",
                event_type="hero_died",
                summary=f"Hero died (9-chal deaths={deaths})",
                payload=payload,
            )
            return {"ok": True, "event_type": "hero_died", "counters": counters}

        if ev == "boss_slain":
            session = await self._load_session()
            session["death_cost_deaths"] = 0
            boss = str(payload.get("boss") or "").strip().lower()
            depth = int(payload.get("depth") or self._get_current_depth() or 0)
            poll_started = None
            poll_error = None
            if (boss == "goo" or depth == 5) and not session.get("hero_name_goo_polled"):
                ok_poll, poll_data = await self.hero_name.start_poll(4, trigger="goo_kill")
                if ok_poll:
                    session["hero_name_goo_polled"] = True
                    poll_started = poll_data
                else:
                    poll_error = str(poll_data.get("error") or "")
            await self._save_session(session)
            summary_boss = boss or f"depth {depth}"
            if poll_started:
                summary = f"Boss slain: {summary_boss} (started native hero name poll {poll_started['poll_id']})"
            elif poll_error:
                summary = f"Boss slain: {summary_boss} (hero name poll skipped: {poll_error})"
            else:
                summary = f"Boss slain: {summary_boss}"
            await self.db.append_audit(
                category="game",
                source="game",
                event_type="boss_slain",
                summary=summary,
                payload=payload,
            )
            return {
                "ok": True,
                "event_type": "boss_slain",
                "poll_started": poll_started,
                "poll_error": poll_error,
            }

        return {"ok": True, "event_type": ev}
