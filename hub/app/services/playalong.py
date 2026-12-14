"""Play Along installed-client account linking, state sync, commands, and rewards."""
from __future__ import annotations

import math
import secrets
import time
from typing import Any, Optional

from hub.app.db import HubDatabase
from hub.app.services.bestiary import BestiaryService
from hub.app.services.economy import (
    DEATH_COST_EXEMPT_COMMANDS,
    NATIVE_DEPTH,
    SUMMON_COOLDOWN_SEC,
    EconomyService,
    compute_spawn_cost,
)
from hub.app.services.promos import PromoService

LINK_CODE_ALPHABET: str = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
LINK_CODE_TTL_SEC: int = 300
LINKED_TOKENS_COUNTER_KEY: str = "play_along_linked_tokens"

_CMD_COST_SPEC: tuple[tuple[str, str], ...] = (
    ("heal", "cost_per_heal"),
    ("cleanse", "cost_per_cleanse"),
    ("buff", "cost_per_buff"),
    ("bee", "cost_per_ally_bee"),
    ("ward", "cost_per_ward"),
    ("ring_of_wealth", "cost_per_ring_of_wealth"),
    ("dew", "cost_per_dew"),
    ("gold", "cost_per_gold"),
    ("bomb", "cost_per_bomb"),
    ("trap", "cost_per_trap"),
    ("wand", "cost_per_wand"),
    ("scroll", "cost_per_scroll"),
    ("gas", "cost_per_gas"),
    ("plant", "cost_per_plant"),
    ("corrupt_ally", "cost_per_corrupt_ally"),
    ("hex", "cost_per_hex"),
    ("degrade", "cost_per_degrade"),
    ("sabotage", "cost_per_sabotage"),
    ("transmute", "cost_per_transmute"),
)

_MILESTONE_MAP: dict[str, tuple[str, str, str]] = {
    "goo": ("Goo defeated", "boss_goo_pts", "chat"),
    "tengu": ("Tengu defeated", "boss_tengu_pts", "chat"),
    "dm300": ("DM-300 defeated", "boss_dm300_pts", "chat"),
    "king": ("Dwarf King defeated", "boss_king_pts", "chat"),
    "yog": ("Yog-Dzewa defeated", "boss_yog_pts", "chat"),
    "victory": ("Run Victory!", "victory_donor_pts", "donor"),
}


class PlayAlongService:
    """Manages Play Along client linking (!link), economy state, commands, and rewards."""

    def __init__(
        self,
        db: HubDatabase,
        economy: EconomyService,
        promos: PromoService,
        bestiary: BestiaryService,
    ):
        self.db = db
        self.economy = economy
        self.promos = promos
        self.bestiary = bestiary
        self._pending_link_codes: dict[str, dict[str, Any]] = {}

    async def _load_tokens(self) -> dict[str, dict[str, Any]]:
        raw = await self.db.get_counter(LINKED_TOKENS_COUNTER_KEY)
        if isinstance(raw, dict):
            return {
                str(k): dict(v)
                for k, v in raw.items()
                if isinstance(v, dict)
            }
        return {}

    async def _save_tokens(self, tokens: dict[str, dict[str, Any]]) -> None:
        await self.db.set_counter(LINKED_TOKENS_COUNTER_KEY, tokens)

    async def get_linked_client(self, token: str) -> Optional[dict[str, Any]]:
        tok = (token or "").strip()
        if not tok:
            return None
        tokens = await self._load_tokens()
        entry = tokens.get(tok)
        return dict(entry) if isinstance(entry, dict) else None

    async def list_linked_clients(self) -> list[dict[str, Any]]:
        tokens = await self._load_tokens()
        out: list[dict[str, Any]] = []
        for tok, rec in tokens.items():
            item = dict(rec)
            item["token_prefix"] = str(tok)[:8]
            out.append(item)
        out.sort(key=lambda r: int(r.get("linked_at") or 0), reverse=True)
        return out

    async def unlink_client(self, token_or_username: str) -> int:
        target = (token_or_username or "").strip()
        if not target:
            return 0
        low = target.lower()
        tokens = await self._load_tokens()
        removed = 0
        for tok in list(tokens.keys()):
            rec = tokens.get(tok) or {}
            uname = str(rec.get("username") or "").strip().lower()
            if tok == target or (uname and uname == low):
                del tokens[tok]
                removed += 1
        if removed:
            await self._save_tokens(tokens)
        return removed

    async def create_link_code(self, token: str) -> dict[str, Any]:
        tok = (token or "").strip()
        if not tok or len(tok) > 64:
            return {"ok": False, "error": "Invalid client token"}

        now = int(time.time())
        for k in list(self._pending_link_codes.keys()):
            if int(self._pending_link_codes[k].get("expires") or 0) <= now:
                del self._pending_link_codes[k]

        tokens = await self._load_tokens()
        linked = dict(tokens[tok]) if isinstance(tokens.get(tok), dict) else None

        for code, info in self._pending_link_codes.items():
            if info.get("token") == tok:
                info["expires"] = now + LINK_CODE_TTL_SEC
                return {
                    "ok": True,
                    "code": code,
                    "expires_in": LINK_CODE_TTL_SEC,
                    "linked": linked,
                }

        code = ""
        for _ in range(16):
            cand = "".join(secrets.choice(LINK_CODE_ALPHABET) for _ in range(6))
            if cand not in self._pending_link_codes:
                code = cand
                break
        if not code:
            return {"ok": False, "error": "Could not allocate link code"}

        self._pending_link_codes[code] = {"token": tok, "expires": now + LINK_CODE_TTL_SEC}
        return {
            "ok": True,
            "code": code,
            "expires_in": LINK_CODE_TTL_SEC,
            "linked": linked,
        }

    async def redeem_link_code(
        self,
        *,
        code: str,
        username: str,
        platform: str,
        is_sub: bool = False,
        is_member: bool = False,
    ) -> dict[str, Any]:
        clean_code = (code or "").strip().upper()
        if not clean_code:
            return {
                "ok": False,
                "message": f"@{username} Usage: !link <code> (click Link in your Play Along game client to get a code)",
            }

        now = int(time.time())
        for k in list(self._pending_link_codes.keys()):
            if int(self._pending_link_codes[k].get("expires") or 0) <= now:
                del self._pending_link_codes[k]

        entry = self._pending_link_codes.pop(clean_code, None)
        if not entry or int(entry.get("expires") or 0) <= now:
            return {
                "ok": False,
                "message": (
                    f"@{username} Invalid or expired link code. "
                    "Click 'Link (!link)' in your game client for a fresh code."
                ),
            }

        tok = str(entry.get("token") or "").strip()
        if not tok:
            return {"ok": False, "message": f"@{username} Invalid link request."}

        tokens = await self._load_tokens()
        user_low = username.strip().lower()
        for existing_tok in list(tokens.keys()):
            rec = tokens.get(existing_tok) or {}
            if str(rec.get("username") or "").strip().lower() == user_low and existing_tok != tok:
                del tokens[existing_tok]

        tokens[tok] = {
            "username": username.strip(),
            "platform": (platform or "twitch").strip().lower(),
            "is_sub": bool(is_sub),
            "is_member": bool(is_member),
            "linked_at": now,
        }
        await self._save_tokens(tokens)

        return {
            "ok": True,
            "message": (
                f"@{username} Linked! Your Play Along game client can now use your stream points and commands."
            ),
        }

    async def build_client_state(
        self,
        *,
        token: str = "",
        depth_override: Optional[int] = None,
    ) -> dict[str, Any]:
        cfg = await self.db.get_economy_config()
        promo_state = await self.promos.get_promo_state()
        spend_enabled = await self.promos.get_spend_enabled()
        death_state = await self.economy.get_death_cost_state()
        death_mult = float(death_state.get("multiplier", 1.0) or 1.0)

        free_keys = sorted(
            str(item["key"])
            for item in (promo_state.get("active") or [])
            if isinstance(item, dict) and item.get("key")
        )
        free_set = set(free_keys)

        dp = promo_state.get("double_points") or {}
        dp_active = bool(dp.get("active", False))
        dp_sec_left = int(dp.get("seconds_remaining", 0) or 0)

        depth = depth_override if depth_override is not None else self.economy._get_current_depth()
        cursed_cnt = self.economy._get_equipped_cursed_count()

        def _inflate(cmd_id: str, base_cost: int) -> int:
            if base_cost <= 0:
                return 0
            if death_mult <= 1.0 or cmd_id in DEATH_COST_EXEMPT_COMMANDS:
                return base_cost
            return max(1, int(math.ceil(base_cost * death_mult)))

        costs: dict[str, int] = {}
        for cmd_id, cfg_key in _CMD_COST_SPEC:
            base = 0 if cfg_key in free_set else int(cfg.get(cfg_key, 0) or 0)
            costs[cmd_id] = _inflate(cmd_id, base)
        costs["row"] = costs["ring_of_wealth"]

        curse_base = 0 if "cost_per_curse" in free_set else int(cfg.get("cost_per_curse", 100) or 100)
        curse_scaled = int(math.ceil(curse_base * (1.0 + 0.5 * max(0, cursed_cnt)))) if curse_base > 0 else 0
        costs["curse"] = _inflate("curse", curse_scaled)

        monster_cfg_map = cfg.get("cost_per_monster") or {}
        monsters = sorted(set(list(monster_cfg_map.keys()) + list(NATIVE_DEPTH.keys())))
        monster_costs: dict[str, int] = {}
        champion_costs: dict[str, int] = {}
        for m in monsters:
            ck = f"cost_per_monster.{m}"
            raw_spawn = compute_spawn_cost(m, cfg, depth=depth)
            m_base = 0 if ck in free_set else raw_spawn
            c_base = 0 if ck in free_set else (2 * raw_spawn)
            monster_costs[m] = _inflate("spawn", m_base)
            champion_costs[m] = _inflate("champion", c_base)

        allowed_roles = cfg.get("command_allowed_roles") or {}
        disabled_set = {str(k) for k, v in allowed_roles.items() if v == "disabled"}
        if "row" in disabled_set or "ring_of_wealth" in disabled_set:
            disabled_set.update(("row", "ring_of_wealth"))
        disabled_commands = sorted(disabled_set)

        best = await self.bestiary.get_hud_payload()
        bestiary_summary = {
            "level": int(best.get("level", 1) or 1),
            "zone": str(best.get("zone") or "Sewers"),
            "bar_xp": int(best.get("bar_xp", 0) or 0),
            "bar_threshold": int(best.get("bar_threshold", 0) or 0),
            "unlocked_monsters": list(best.get("unlocked_monsters") or []),
        }

        user_info: dict[str, Any] = {"linked": False}
        linked = await self.get_linked_client(token)
        if linked and linked.get("username"):
            uname = str(linked["username"]).strip()
            plat = str(linked.get("platform") or "twitch").strip().lower()
            viewer = await self.db.get_or_create_viewer(plat, uname)
            chat_pts = int(viewer.get("chat_points", 0) or 0)
            donor_pts = int(viewer.get("donor_points", 0) or 0)
            cap = self.economy._chat_cap_for_user(uname, cfg)
            session = await self.economy._load_session()
            ukey = uname.lower()
            fard_map = session.get("fard_used") or {}
            fard_used = bool(fard_map.get(ukey)) if isinstance(fard_map, dict) else (ukey in fard_map)
            last_summon = int((session.get("summon_last_ts") or {}).get(ukey, 0) or 0)
            now = int(time.time())
            summon_cd = (
                0
                if self.economy._ignores_cooldowns(uname, cfg) or not last_summon
                else max(0, SUMMON_COOLDOWN_SEC - (now - last_summon))
            )
            user_info = {
                "linked": True,
                "username": uname,
                "platform": plat,
                "chat_pts": chat_pts,
                "donor_pts": donor_pts,
                "total_pts": chat_pts + donor_pts,
                "chat_cap": int(cap) if cap is not None else int(cfg.get("chat_point_cap", 1000) or 1000),
                "fard_used": fard_used,
                "summon_cooldown_sec": summon_cd,
            }

        return {
            "spend_disabled": not spend_enabled,
            "double_points_active": dp_active,
            "double_points_sec_left": dp_sec_left,
            "death_cost_mult": death_mult,
            "bank_ratio_manual": float(cfg.get("bank_ratio_manual", 0.10) or 0.10),
            "costs": costs,
            "monster_costs": monster_costs,
            "champion_costs": champion_costs,
            "free_keys": free_keys,
            "disabled_commands": disabled_commands,
            "bestiary": bestiary_summary,
            "user": user_info,
        }

    async def execute_client_command(self, *, token: str, raw_message: str) -> dict[str, Any]:
        tok = (token or "").strip()
        raw_msg = (raw_message or "").strip()
        if raw_msg and not raw_msg.startswith("!"):
            raw_msg = "!" + raw_msg

        linked = await self.get_linked_client(tok)
        if not linked or not linked.get("username"):
            return {
                "ok": False,
                "message": "Link your stream account first (!link <code> in chat)!",
                "pts": None,
                "state": await self.build_client_state(token=tok),
            }

        username = str(linked["username"]).strip()
        platform = str(linked.get("platform") or "twitch").strip().lower()
        result = await self.economy.handle_chat_message(
            {
                "platform": platform,
                "username": username,
                "display_name": username,
                "message": raw_msg,
                "is_subscriber": bool(linked.get("is_sub")),
                "is_member": bool(linked.get("is_member")),
                "is_broadcaster": False,
                "is_mod": False,
                "suppress_reply": True,
            }
        )
        viewer = await self.db.get_or_create_viewer(platform, username)
        total_pts = int(viewer.get("chat_points", 0) or 0) + int(viewer.get("donor_points", 0) or 0)
        ok = bool(result.get("ok", False))
        msg = str(result.get("reply") or result.get("error") or result.get("message") or ("OK" if ok else "Command failed."))
        state = await self.build_client_state(token=tok)
        return {
            "ok": ok,
            "message": msg,
            "pts": total_pts,
            "state": state,
        }

    async def award_milestone(
        self,
        *,
        session_id: str,
        token: str,
        fallback_username: str,
        milestone: str,
    ) -> dict[str, Any]:
        cfg = await self.db.get_economy_config()
        rewards = cfg.get("play_along_rewards") or {}
        if not bool(rewards.get("enabled", True)):
            return {"ok": False, "reason": "disabled"}

        ms_key = (milestone or "").strip().lower()
        spec = _MILESTONE_MAP.get(ms_key)
        if not spec:
            return {"ok": False, "reason": "unknown_milestone"}
        label, cfg_key, kind = spec

        linked = await self.get_linked_client(token)
        if not linked or not linked.get("username"):
            return {
                "ok": False,
                "reason": "unlinked",
                "message": "Link your stream account (!link) to earn Play Along stream points!",
            }

        username = str(linked["username"]).strip()
        platform = str(linked.get("platform") or "twitch").strip().lower()
        sid = (session_id or "").strip() or "default"
        claim_key = f"{sid}|{username.lower()}|{ms_key}"

        session = await self.economy._load_session()
        claims = session.setdefault("play_along_claims", {})
        if claim_key in claims:
            return {"ok": False, "reason": "already_claimed"}

        amount = max(0, int(rewards.get(cfg_key, 0) or 0))
        if amount <= 0:
            claims[claim_key] = int(time.time())
            await self.economy._save_session(session)
            return {"ok": False, "reason": "zero_reward"}

        if kind == "donor":
            await self.economy.grant_flat_donor_points(username, amount, platform=platform)
            awarded = amount
        else:
            ignore_cap = bool(rewards.get("boss_ignore_chat_cap", False))
            if ignore_cap:
                viewer = await self.db.get_or_create_viewer(platform, username)
                viewer["chat_points"] = int(viewer.get("chat_points", 0) or 0) + amount
                await self.db.upsert_viewer(viewer)
                awarded = amount
            else:
                awarded, _ = await self.economy._award_chat_points(
                    platform, username, amount, cfg, update_activity=False
                )

        claims[claim_key] = int(time.time())
        await self.economy._save_session(session)

        viewer = await self.db.get_or_create_viewer(platform, username)
        new_total = int(viewer.get("chat_points", 0) or 0) + int(viewer.get("donor_points", 0) or 0)
        return {
            "ok": True,
            "awarded": int(awarded),
            "username": username,
            "label": label,
            "kind": kind,
            "pts": new_total,
        }

    async def award_kill_exp(
        self,
        *,
        session_id: str,
        token: str,
        fallback_username: str,
        exp: int,
        depth: int = 0,
    ) -> dict[str, Any]:
        cfg = await self.db.get_economy_config()
        rewards = cfg.get("play_along_rewards") or {}
        if not bool(rewards.get("kill_rewards_enabled", True)):
            return {"ok": False, "reason": "disabled"}

        exp_i = max(0, int(exp or 0))
        rate = float(rewards.get("kill_donor_per_exp", 1.0) or 0.0)
        amount = int(exp_i * rate)
        if amount <= 0:
            return {"ok": False, "reason": "zero_reward", "exp": exp_i}

        linked = await self.get_linked_client(token)
        if not linked or not linked.get("username"):
            return {
                "ok": False,
                "reason": "unlinked",
                "message": "Link your stream account (!link) to earn Play Along stream points!",
            }

        username = str(linked["username"]).strip()
        platform = str(linked.get("platform") or "twitch").strip().lower()
        await self.economy.grant_flat_donor_points(username, amount, platform=platform)
        viewer = await self.db.get_or_create_viewer(platform, username)
        new_total = int(viewer.get("chat_points", 0) or 0) + int(viewer.get("donor_points", 0) or 0)
        return {
            "ok": True,
            "awarded": amount,
            "username": username,
            "exp": exp_i,
            "depth": int(depth or 0),
            "pts": new_total,
        }
