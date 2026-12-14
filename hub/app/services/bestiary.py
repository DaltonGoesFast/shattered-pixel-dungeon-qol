"""Bestiary progression service: co-op XP bar, sprint, rolling heat, hall of fame, shatter events, summon march."""
from __future__ import annotations

import copy
import math
import random
import time
from typing import Any, Awaitable, Callable, Optional

from hub.app.db import DEFAULT_BESTIARY_STATE, DEFAULT_ECONOMY_CONFIG, HubDatabase
from hub.app.services.promos import PromoService

SIDECAR_CHAT_LABEL: dict[str, str] = {
    "cost_per_plant": "!plant",
    "cost_per_debuff": "!debuff",
    "cost_per_corrupt_ally": "!corruptally",
    "cost_per_trap": "!trap",
    "cost_per_gas": "!gas",
    "cost_per_bomb": "!bomb",
    "cost_per_wand": "!wand",
    "cost_per_hex": "!hex",
    "cost_per_degrade": "!degrade",
    "cost_per_sabotage": "!sabotage",
    "cost_per_curse": "!curse",
    "cost_per_scroll": "!scroll",
    "cost_per_transmute": "!transmute",
    "cost_per_dew": "!dew",
    "cost_per_ally_bee": "!bee",
    "cost_per_ward": "!ward",
}

MAX_SUMMON_EVENTS = 200


def _pip_fractions(pip_count: int) -> list[float]:
    n = max(0, int(pip_count))
    if n <= 0:
        return []
    return [float(i) / float(n + 1) for i in range(1, n + 1)]


def _weighted_pick(items: list[tuple[Any, float]]) -> Any:
    cleaned = [(it, max(0.0, float(w))) for it, w in items if w and float(w) > 0]
    if not cleaned:
        return None
    total = sum(w for _, w in cleaned)
    r = random.random() * total
    acc = 0.0
    for it, w in cleaned:
        acc += w
        if r <= acc:
            return it
    return cleaned[-1][0]


class BestiaryService:
    """Authoritative Bestiary progression & summon march controller backed by SQLite."""

    def __init__(
        self,
        db: HubDatabase,
        promos: PromoService,
        *,
        on_bestiary_update: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_summon_march: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_play_sfx: Optional[Callable[[str, float, bool], Awaitable[None]]] = None,
        grant_sprint_donor: Optional[Callable[[str, int], Awaitable[None]]] = None,
    ):
        self.db = db
        self.promos = promos
        self._on_bestiary_update = on_bestiary_update
        self._on_summon_march = on_summon_march
        self._on_play_sfx = on_play_sfx
        self._grant_sprint_donor = grant_sprint_donor
        self._march_seq = 0

    async def get_config(self) -> dict[str, Any]:
        default_cfg = copy.deepcopy(DEFAULT_ECONOMY_CONFIG["bestiary_config"])
        raw = await self.db.get_economy_value("bestiary_config", default_cfg)
        if not isinstance(raw, dict):
            return default_cfg
        cfg = copy.deepcopy(default_cfg)
        for k, v in raw.items():
            if k == "levels":
                continue
            if k in ("soft_floor", "shatter_event") and isinstance(v, dict) and isinstance(cfg.get(k), dict):
                merged_sub = copy.deepcopy(cfg[k])
                merged_sub.update(v)
                cfg[k] = merged_sub
            else:
                cfg[k] = v
        if isinstance(raw.get("levels"), list) and raw["levels"]:
            cfg["levels"] = raw["levels"]
        return cfg

    async def update_config(self, updates: dict[str, Any]) -> tuple[dict[str, Any], dict[str, Any]]:
        """Persist updated bestiary_config to economy_config and broadcast bestiary_update."""
        cfg = await self.get_config()
        if isinstance(updates, dict):
            for k, v in updates.items():
                if k in ("soft_floor", "shatter_event") and isinstance(v, dict) and isinstance(cfg.get(k), dict):
                    merged_sub = copy.deepcopy(cfg[k])
                    merged_sub.update(v)
                    cfg[k] = merged_sub
                elif k == "levels":
                    if isinstance(v, list) and v:
                        cfg["levels"] = v
                else:
                    cfg[k] = v
        await self.db.set_economy_value("bestiary_config", cfg)
        hud = await self.get_hud_payload()
        if self._on_bestiary_update is not None:
            await self._on_bestiary_update(hud)
        return cfg, hud

    async def _load_state(self) -> dict[str, Any]:
        raw = await self.db.get_bestiary_value("current", DEFAULT_BESTIARY_STATE)
        st = copy.deepcopy(DEFAULT_BESTIARY_STATE)
        if isinstance(raw, dict):
            st.update(raw)
        st["level"] = max(1, int(st.get("level", 1) or 1))
        st["bar_xp"] = max(0, int(st.get("bar_xp", 0) or 0))
        return st

    async def _save_state(self, state: dict[str, Any]) -> None:
        await self.db.set_bestiary_value("current", state)

    def _level_entry(self, level: int, cfg: dict[str, Any]) -> dict[str, Any]:
        for entry in cfg.get("levels") or []:
            if int(entry.get("level", 0)) == level:
                return entry
        return {"level": level, "zone": f"Level {level}", "bar_threshold": 0, "pip_count": 3, "monsters": []}

    def _max_level(self, cfg: dict[str, Any]) -> int:
        lvls = [int(e.get("level", 1)) for e in (cfg.get("levels") or [])]
        return max(lvls) if lvls else 1

    def _monster_level_map(self, cfg: dict[str, Any]) -> dict[str, int]:
        out: dict[str, int] = {}
        for entry in cfg.get("levels") or []:
            lvl = int(entry.get("level", 1))
            for m in entry.get("monsters") or []:
                out[str(m).strip().lower()] = lvl
        return out

    def unlocked_monsters(self, level: int, cfg: dict[str, Any]) -> list[str]:
        out: list[str] = []
        for entry in cfg.get("levels") or []:
            if int(entry.get("level", 99)) <= level:
                for m in entry.get("monsters") or []:
                    mid = str(m).strip().lower()
                    if mid and mid not in out:
                        out.append(mid)
        return out

    async def resolve_monster(self, raw: str) -> tuple[Optional[str], Optional[str]]:
        cfg = await self.get_config()
        state = await self._load_state()
        level = int(state["level"])
        bar_xp = int(state["bar_xp"])
        pool = self.unlocked_monsters(level, cfg)
        if not pool:
            return None, "No monsters unlocked yet."
        cleaned = (raw or "").strip().lower()
        if not cleaned:
            return random.choice(pool), None
        mmap = self._monster_level_map(cfg)
        if cleaned not in mmap:
            return None, "Unknown monster. Try: rat, gnoll, bat, brute..."
        need = mmap[cleaned]
        if need > level:
            thresh = int(self._level_entry(level, cfg).get("bar_threshold", 0) or 0)
            rem = max(0, thresh - bar_xp) if thresh > 0 else 0
            zone = str(self._level_entry(need, cfg).get("zone") or f"Level {need}")
            return None, f"Need Bestiary Lv {need} ({zone}) - {rem} XP left on current level."
        return cleaned, None

    async def monster_xp(self, monster: str, cfg: Optional[dict[str, Any]] = None) -> int:
        cfg = cfg or await self.get_config()
        econ = await self.db.get_economy_config()
        cost = int(
            (econ.get("cost_per_monster") or {}).get(
                monster.lower(), econ.get("default_monster_cost", 100)
            )
        )
        base_xp = max(2, cost // 5)
        mult = float(cfg.get("summon_exp_multiplier", 1.0) or 1.0)
        if mult <= 0.0:
            return 0
        if mult != 1.0:
            return max(1, int(round(base_xp * mult)))
        return base_xp

    @staticmethod
    def spend_xp_from_cost(cost: int) -> int:
        c = int(cost or 0)
        if c <= 0:
            return 0
        return max(2, c // 5)

    def _prune_heat(self, events: list[dict[str, Any]], now: int, window_sec: int) -> list[dict[str, Any]]:
        cutoff = now - window_sec
        return [e for e in events if int(e.get("ts", 0)) > cutoff]

    def _heat_scores(self, events: list[dict[str, Any]]) -> tuple[dict[str, int], dict[str, str]]:
        scores: dict[str, int] = {}
        display_map: dict[str, str] = {}
        for e in events:
            u = str(e.get("user") or "").strip()
            if not u:
                continue
            k = u.lower()
            display_map[k] = u
            scores[k] = scores.get(k, 0) + int(e.get("xp", 0) or 0)
        return scores, display_map

    def _leader_from_scores(
        self, scores: dict[str, int], display_map: dict[str, str]
    ) -> tuple[str, int]:
        if not scores:
            return "", 0
        top_xp = max(scores.values())
        if top_xp <= 0:
            return "", 0
        candidates = sorted(u for u, xp in scores.items() if xp == top_xp)
        key = candidates[0]
        return display_map.get(key, key), top_xp

    def _sprint_ineligible(self, state: dict[str, Any]) -> set[str]:
        out: set[str] = set()
        for u in state.get("sprint_winners") or []:
            k = str(u or "").strip().lower()
            if k:
                out.add(k)
        for entry in state.get("hall_of_fame") or []:
            k = str((entry or {}).get("user") or "").strip().lower()
            if k:
                out.add(k)
        return out

    def _sprint_scores(self, state: dict[str, Any]) -> tuple[dict[str, int], dict[str, str]]:
        scores: dict[str, int] = {}
        display_map: dict[str, str] = {}
        for k, v in (state.get("sprint_xp") or {}).items():
            key = str(k).strip().lower()
            if not key:
                continue
            if isinstance(v, dict):
                scores[key] = int(v.get("xp", 0) or 0)
                display_map[key] = str(v.get("display") or key)
            else:
                scores[key] = int(v or 0)
                display_map[key] = key
        return scores, display_map

    def _eligible_sprint_ranked(self, state: dict[str, Any]) -> list[tuple[str, str, int]]:
        scores, display_map = self._sprint_scores(state)
        ineligible = self._sprint_ineligible(state)
        ranked = sorted(
            ((k, xp) for k, xp in scores.items() if xp > 0 and k not in ineligible),
            key=lambda kv: (-kv[1], kv[0]),
        )
        return [(k, display_map.get(k, k), xp) for k, xp in ranked]

    async def get_heat_leader(self) -> tuple[str, int]:
        cfg = await self.get_config()
        state = await self._load_state()
        now = int(time.time())
        window = max(60, int(cfg.get("heat_window_sec", 900) or 900))
        events = self._prune_heat(list(state.get("heat_events") or []), now, window)
        scores, dmap = self._heat_scores(events)
        return self._leader_from_scores(scores, dmap)

    async def is_heat_leader(self, username: str) -> bool:
        want = (username or "").strip().lower()
        if not want:
            return False
        leader, xp = await self.get_heat_leader()
        return bool(leader and xp > 0 and leader.strip().lower() == want)

    async def get_user_stats(self, username: str) -> dict[str, int]:
        key = (username or "").strip().lower()
        cfg = await self.get_config()
        state = await self._load_state()
        scores, _ = self._sprint_scores(state)
        sprint_xp = int(scores.get(key, 0))
        window = max(60, int(cfg.get("heat_window_sec", 900) or 900))
        events = self._prune_heat(list(state.get("heat_events") or []), int(time.time()), window)
        hscores, _ = self._heat_scores(events)
        heat_xp = int(hscores.get(key, 0))
        counts = state.get("session_summon_counts") or {}
        summon_count = 0
        for ck, cv in counts.items():
            if str(ck).strip().lower() == key:
                summon_count += int(cv or 0)
        return {"sprint_xp": sprint_xp, "heat_xp": heat_xp, "session_summons": summon_count}

    async def get_sprint_standing(self, username: str = "") -> dict[str, Any]:
        key = (username or "").strip().lower()
        state = await self._load_state()
        scores, _ = self._sprint_scores(state)
        ineligible = self._sprint_ineligible(state)
        ranked = self._eligible_sprint_ranked(state)
        leader = ranked[0][1] if ranked else ""
        leader_xp = ranked[0][2] if ranked else 0
        second_xp = ranked[1][2] if len(ranked) > 1 else 0
        gap = max(0, leader_xp - second_xp) if ranked else 0
        your_xp = int(scores.get(key, 0)) if key else 0
        crowned = bool(key and key in ineligible)
        rank = None
        if key and not crowned and your_xp > 0:
            for idx, (rk, _, _) in enumerate(ranked, 1):
                if rk == key:
                    rank = idx
                    break
        return {
            "leader": leader,
            "leader_xp": leader_xp,
            "gap": gap,
            "your_xp": your_xp,
            "rank": rank,
            "crowned": crowned,
            "eligible_count": len(ranked),
        }

    def _soft_floor_multiplier(
        self, username: str, state: dict[str, Any], cfg: dict[str, Any], now: int
    ) -> tuple[float, bool]:
        sf = cfg.get("soft_floor")
        if not isinstance(sf, dict) or not bool(sf.get("enabled", False)):
            return 1.0, False
        key = (username or "").strip().lower()
        if not key:
            return 1.0, False
        excl = {str(u).strip().lower() for u in (sf.get("exclude_users") or []) if u}
        if key in excl:
            return 1.0, False
        if key in self._sprint_ineligible(state):
            return 1.0, False
        window = max(60, int(cfg.get("heat_window_sec", 900) or 900))
        events = self._prune_heat(list(state.get("heat_events") or []), now, window)
        hscores, hdmap = self._heat_scores(events)
        heat_leader, _ = self._leader_from_scores(hscores, hdmap)
        if heat_leader and heat_leader.lower() == key:
            return 1.0, False
        counts = state.get("session_summon_counts") or {}
        unique_keys = {str(k).strip().lower() for k in counts.keys() if k}
        unique_keys.add(key)
        min_unique = max(1, int(sf.get("min_unique_summoners", 10) or 10))
        if len(unique_keys) < min_unique:
            return 1.0, False
        top_n = max(1, int(sf.get("top_n", 3) or 3))
        ranked = self._eligible_sprint_ranked(state)
        if len(ranked) <= top_n:
            top_band = {rk for rk, _, _ in ranked}
        else:
            cutoff = ranked[top_n - 1][2]
            top_band = {rk for rk, _, xp in ranked if xp >= cutoff}
        if key in top_band:
            return 1.0, False
        bonus = float(sf.get("bonus", 0.25) or 0.0)
        if bonus <= 0:
            return 1.0, False
        return 1.0 + bonus, True

    def _cap_bar_contrib(self, state: dict[str, Any], key: str, add_xp: int, cfg: dict[str, Any]) -> int:
        cap_frac = float(cfg.get("per_user_bar_cap_fraction", 0.0) or 0.0)
        if cap_frac <= 0:
            return max(0, int(add_xp))
        lvl = int(state.get("level", 1))
        thresh = int(self._level_entry(lvl, cfg).get("bar_threshold", 0) or 0)
        if thresh <= 0:
            return max(0, int(add_xp))
        contrib = dict(state.get("bar_contrib") or {})
        already = int(contrib.get(key, 0) or 0)
        cap = int(thresh * cap_frac)
        room = max(0, cap - already)
        actual = min(max(0, int(add_xp)), room)
        contrib[key] = already + actual
        state["bar_contrib"] = contrib
        return actual

    async def _roll_shatter_monster(self, level: int, cfg: dict[str, Any]) -> str:
        se = cfg.get("shatter_event") or {}
        jackpot = float(se.get("jackpot_chance", 0.01) or 0.0)
        if random.random() < jackpot:
            return "eye" if random.random() < 0.5 else "scorpio"
        econ = await self.db.get_economy_config()
        costs = econ.get("cost_per_monster") or {}
        default_cost = int(econ.get("default_monster_cost", 100) or 100)
        monsters = [str(m).strip().lower() for m in (self._level_entry(level, cfg).get("monsters") or [])]
        weights: list[tuple[str, float]] = []
        for m in monsters:
            c = max(1, int(costs.get(m, default_cost)))
            weights.append((m, float(max(1, round(300.0 / c)))))
        if not weights:
            return "rat"
        rat_cap = float(se.get("rat_max_fraction", 0.25) or 0.25)
        total = sum(w for _, w in weights)
        rat_w = next((w for m, w in weights if m == "rat"), 0.0)
        if rat_w > 0 and total > 0 and (rat_w / total) > rat_cap and rat_cap < 1.0:
            other = total - rat_w
            if other > 0:
                new_rat = (rat_cap / (1.0 - rat_cap)) * other
                weights = [(m, new_rat if m == "rat" else w) for m, w in weights]
        return str(_weighted_pick(weights) or "rat")

    async def _roll_shatter_sidecar(self, level: int, cfg: dict[str, Any]) -> Optional[str]:
        se = cfg.get("shatter_event") or {}
        chances = se.get("sidecar_chance_by_level") or {}
        chance = float(chances.get(str(level), chances.get(level, 1.0)) or 0.0)
        if random.random() >= chance:
            return None
        econ = await self.db.get_economy_config()
        hostile_keys = list(se.get("hostile_keys") or [])
        helpful_keys = list(se.get("helpful_keys") or [])
        helpful_frac = float(se.get("helpful_max_fraction", 0.25) or 0.25)
        hostile = [(k, float(max(1, round(300.0 / max(1, int(econ.get(k, 75) or 75)))))) for k in hostile_keys]
        helpful = [(k, float(max(1, round(300.0 / max(1, int(econ.get(k, 25) or 25)))))) for k in helpful_keys]
        x = sum(w for _, w in hostile)
        h = sum(w for _, w in helpful)
        if helpful and h > 0 and 0 < helpful_frac < 1.0:
            max_h = x * helpful_frac / (1.0 - helpful_frac)
            if h > max_h and max_h > 0:
                scale = max_h / h
                helpful = [(k, w * scale) for k, w in helpful]
        elif helpful_frac <= 0:
            helpful = []
        picked = _weighted_pick(hostile + helpful)
        return str(picked) if picked else None

    async def _grant_shatter_event(
        self,
        state: dict[str, Any],
        cfg: dict[str, Any],
        level: int,
        *,
        reason: str,
        pip_index: Optional[int] = None,
    ) -> Optional[dict[str, Any]]:
        se = cfg.get("shatter_event") or {}
        if not bool(se.get("enabled", True)):
            return None
        if not await self.promos.get_spend_enabled():
            return None
        duration = max(5, int(se.get("duration_sec", 60) or 60))
        monster = await self._roll_shatter_monster(level, cfg)
        monster_key = f"cost_per_monster.{monster}"
        sidecar_key = await self._roll_shatter_sidecar(level, cfg)
        keys = [monster_key]
        if sidecar_key:
            keys.append(sidecar_key)
        await self.promos.extend_free_keys(keys, duration)
        state["last_shatter_seq"] = int(state.get("last_shatter_seq", 0) or 0) + 1
        state["last_shatter_ts"] = int(time.time())
        return {
            "reason": reason,
            "level": level,
            "zone": str(self._level_entry(level, cfg).get("zone") or f"Level {level}"),
            "monster": monster,
            "monster_cost_key": monster_key,
            "sidecar_cost_key": sidecar_key,
            "sidecar_label": SIDECAR_CHAT_LABEL.get(sidecar_key or "", sidecar_key),
            "duration_sec": duration,
            "pip_index": pip_index,
            "cost_keys": keys,
            "seq": int(state["last_shatter_seq"]),
        }

    async def _advance_bar(
        self, state: dict[str, Any], add_xp: int, cfg: dict[str, Any], now: int
    ) -> tuple[bool, Optional[dict[str, Any]], list[dict[str, Any]], bool, list[tuple[str, int]]]:
        max_lvl = self._max_level(cfg)
        leveled_up = False
        halls_looped = False
        level_up_info: Optional[dict[str, Any]] = None
        shatter_events: list[dict[str, Any]] = []
        donor_grants: list[tuple[str, int]] = []
        state["bar_xp"] = int(state.get("bar_xp", 0)) + max(0, int(add_xp))

        base_purse = int(cfg.get("sprint_donor_reward", 100) or 0)
        step_purse = int(cfg.get("sprint_donor_reward_per_level", base_purse) or 0)

        for _ in range(20):
            cur = int(state["level"])
            entry = self._level_entry(cur, cfg)
            thresh = max(0, int(entry.get("bar_threshold", 0) or 0))
            if thresh <= 0:
                if cur >= max_lvl:
                    state["bar_xp"] = 0
                break

            progress = min(int(state["bar_xp"]), thresh)
            pip_count = int(entry.get("pip_count", 3) or 0)
            fractions = _pip_fractions(pip_count)
            claimed_set = {int(x) for x in (state.get("shatter_claimed_pips") or [])}
            if await self.promos.get_spend_enabled():
                for i, frac in enumerate(fractions, 1):
                    if i in claimed_set:
                        continue
                    need = int(math.ceil(float(thresh) * frac))
                    if progress >= need:
                        ev = await self._grant_shatter_event(state, cfg, cur, reason="pip", pip_index=i)
                        if ev:
                            claimed_set.add(i)
                            shatter_events.append(ev)
                state["shatter_claimed_pips"] = sorted(claimed_set)

            if int(state["bar_xp"]) < thresh:
                break

            overflow = int(state["bar_xp"]) - thresh
            ranked = self._eligible_sprint_ranked(state)
            winner_key, winner_display, winner_xp = ranked[0] if ranked else ("", "", 0)
            donor_reward = max(0, base_purse + (cur - 1) * step_purse) if winner_key else 0
            zone = str(entry.get("zone") or f"Level {cur}")

            if cur >= max_lvl:
                if winner_key:
                    hall = list(state.get("hall_of_fame") or [])
                    replaced = False
                    row = {"level": cur, "zone": zone, "user": winner_display, "xp": winner_xp, "ts": now}
                    for idx, ex in enumerate(hall):
                        if int(ex.get("level", -1)) == cur:
                            hall[idx] = row
                            replaced = True
                            break
                    if not replaced:
                        hall.append(row)
                    state["hall_of_fame"] = hall
                    winners = list(state.get("sprint_winners") or [])
                    if winner_key not in {str(w).lower() for w in winners}:
                        winners.append(winner_key)
                    state["sprint_winners"] = winners
                    if donor_reward > 0:
                        donor_grants.append((winner_display, donor_reward))
                ev = await self._grant_shatter_event(state, cfg, cur, reason="halls_loop")
                if ev:
                    shatter_events.append(ev)
                state["shatter_claimed_pips"] = []
                state["sprint_xp"] = {}
                state["bar_contrib"] = {}
                state["bar_xp"] = max(0, overflow)
                state["last_level_up_ts"] = now
                halls_looped = True
                if not leveled_up and not (level_up_info or {}).get("winner"):
                    level_up_info = {
                        "reason": "halls_loop",
                        "from_level": cur,
                        "to_level": cur,
                        "from_zone": zone,
                        "to_zone": zone,
                        "winner": winner_display,
                        "winner_xp": winner_xp,
                        "newly_unlocked": [],
                        "donor_reward": donor_reward,
                    }
                continue

            # Level up
            new_level = cur + 1
            new_zone = str(self._level_entry(new_level, cfg).get("zone") or f"Level {new_level}")
            newly_unlocked = sorted(
                set(self.unlocked_monsters(new_level, cfg)) - set(self.unlocked_monsters(cur, cfg))
            )
            hall = list(state.get("hall_of_fame") or [])
            hall.append({"level": cur, "zone": zone, "user": winner_display, "xp": winner_xp, "ts": now})
            state["hall_of_fame"] = hall
            if winner_key:
                winners = list(state.get("sprint_winners") or [])
                if winner_key not in {str(w).lower() for w in winners}:
                    winners.append(winner_key)
                state["sprint_winners"] = winners
                if donor_reward > 0:
                    donor_grants.append((winner_display, donor_reward))
            ev = await self._grant_shatter_event(state, cfg, cur, reason="level_up")
            if ev:
                shatter_events.append(ev)
            state["level"] = new_level
            state["bar_xp"] = max(0, overflow)
            state["sprint_xp"] = {}
            state["bar_contrib"] = {}
            state["shatter_claimed_pips"] = []
            state["last_level_up_ts"] = now
            leveled_up = True
            level_up_info = {
                "reason": "level_up",
                "from_level": cur,
                "to_level": new_level,
                "from_zone": zone,
                "to_zone": new_zone,
                "winner": winner_display,
                "winner_xp": winner_xp,
                "newly_unlocked": newly_unlocked,
                "donor_reward": donor_reward,
            }

        return leveled_up, level_up_info, shatter_events, halls_looped, donor_grants

    async def apply_summon(self, username: str, monster: str, platform: str = "twitch") -> dict[str, Any]:
        """Record a viewer !summon, advance Bestiary XP/sprint/heat, emit summon_march + SFX + bestiary_update."""
        clean_user = (username or "").strip()
        key = clean_user.lower()
        mob = (monster or "").strip().lower()
        if not key or not mob:
            return {"ok": False, "error": "Missing username or monster"}

        cfg = await self.get_config()
        state = await self._load_state()
        now = int(time.time())
        base_xp = await self.monster_xp(mob, cfg)
        mult, soft_floor = self._soft_floor_multiplier(clean_user, state, cfg, now)
        sf_cfg = cfg.get("soft_floor") or {}

        def _boost(x: int, apply_flag: bool) -> int:
            if not apply_flag or mult <= 1.0 + 1e-9 or x <= 0:
                return x
            return max(x + 1, int(math.ceil(x * mult - 1e-12)))

        bar_add = self._cap_bar_contrib(
            state, key, _boost(base_xp, bool(sf_cfg.get("apply_to_bar", True))), cfg
        )
        sprint_add = _boost(base_xp, bool(sf_cfg.get("apply_to_sprint", True)))
        heat_add = _boost(base_xp, bool(sf_cfg.get("apply_to_heat", True)))

        # Update sprint XP
        sprint = dict(state.get("sprint_xp") or {})
        prev_entry = sprint.get(key)
        prev_xp = int(prev_entry.get("xp", 0)) if isinstance(prev_entry, dict) else int(prev_entry or 0)
        sprint[key] = {"xp": prev_xp + sprint_add, "display": clean_user}
        state["sprint_xp"] = sprint

        # Update rolling heat window
        window = max(60, int(cfg.get("heat_window_sec", 900) or 900))
        heat_events = self._prune_heat(list(state.get("heat_events") or []), now, window)
        heat_events.append({"ts": now, "user": clean_user, "xp": heat_add})
        state["heat_events"] = heat_events

        # Update session counts
        counts = dict(state.get("session_summon_counts") or {})
        counts[clean_user] = int(counts.get(clean_user, 0) or 0) + 1
        state["session_summon_counts"] = counts
        last_mobs = dict(state.get("last_monster_by_user") or {})
        last_mobs[key] = mob
        state["last_monster_by_user"] = last_mobs

        leveled_up, level_up_info, shatter_events, halls_looped, donor_grants = await self._advance_bar(
            state, bar_add, cfg, now
        )
        await self._save_state(state)

        # Update viewer row counters
        viewer = await self.db.get_or_create_viewer(platform, clean_user)
        viewer["total_summons"] = int(viewer["total_summons"]) + 1
        viewer["sprint_xp"] = int((state.get("sprint_xp") or {}).get(key, {}).get("xp", 0))
        hscores, _ = self._heat_scores(state["heat_events"])
        viewer["heat_xp"] = int(hscores.get(key, 0))
        viewer["last_activity_ts"] = now
        await self.db.upsert_viewer(viewer)

        # Pay sprint donor purses
        if self._grant_sprint_donor is not None:
            paid: set[str] = set()
            for winner_name, amt in donor_grants:
                wk = winner_name.strip().lower()
                if wk and amt > 0 and wk not in paid:
                    paid.add(wk)
                    await self._grant_sprint_donor(winner_name, amt)

        # Determine active badge for summon march
        badge_info = self._march_badge(clean_user, state, cfg, now)
        self._march_seq += 1
        march_payload = {
            "id": f"sum-{now}-{self._march_seq}",
            "ts": now,
            "monster": mob,
            "username": clean_user,
            "platform": platform,
            "badge": badge_info["badge"],
            "heat_leader": badge_info["heat_leader"],
            "sprint_rank": badge_info["sprint_rank"],
            "crowned": badge_info["crowned"],
        }

        # Persist recent summon march events ring buffer
        recent = await self.db.get_bestiary_value("summon_events", [])
        if not isinstance(recent, list):
            recent = []
        recent.append(march_payload)
        await self.db.set_bestiary_value("summon_events", recent[-MAX_SUMMON_EVENTS:])

        if self._on_summon_march is not None:
            await self._on_summon_march(march_payload)
        if self._on_play_sfx is not None:
            await self._on_play_sfx("summon", 1.0, False)
            if leveled_up or halls_looped:
                await self._on_play_sfx("level_up", 1.0, False)
            if shatter_events:
                await self._on_play_sfx("shatter", 1.0, False)

        event_kind: Optional[str] = None
        if leveled_up or halls_looped:
            event_kind = "level_up"
        elif shatter_events:
            event_kind = "shatter"
        hud_payload = await self.get_hud_payload(event_kind=event_kind)
        if self._on_bestiary_update is not None:
            await self._on_bestiary_update(hud_payload)

        return {
            "ok": True,
            "monster": mob,
            "xp": bar_add,
            "sprint_xp_added": sprint_add,
            "heat_xp_added": heat_add,
            "soft_floor": soft_floor,
            "xp_mult": mult,
            "level": int(state["level"]),
            "leveled_up": leveled_up,
            "halls_looped": halls_looped,
            "level_up_info": level_up_info,
            "shatter_events": shatter_events,
            "march": march_payload,
            "hud": hud_payload,
        }

    async def apply_paid_spend_bar_xp(self, username: str, cost: int) -> dict[str, Any]:
        """Paid in-game commands add co-op bar XP only (not Sprint or Heat)."""
        raw_xp = self.spend_xp_from_cost(cost)
        if raw_xp <= 0:
            return {"ok": True, "xp": 0, "leveled_up": False, "shatter_events": []}
        cfg = await self.get_config()
        state = await self._load_state()
        now = int(time.time())
        key = (username or "").strip().lower()
        bar_add = self._cap_bar_contrib(state, key, raw_xp, cfg)
        if bar_add <= 0:
            return {"ok": True, "xp": 0, "leveled_up": False, "shatter_events": []}

        leveled_up, level_up_info, shatter_events, halls_looped, donor_grants = await self._advance_bar(
            state, bar_add, cfg, now
        )
        await self._save_state(state)

        if self._grant_sprint_donor is not None:
            paid: set[str] = set()
            for winner_name, amt in donor_grants:
                wk = winner_name.strip().lower()
                if wk and amt > 0 and wk not in paid:
                    paid.add(wk)
                    await self._grant_sprint_donor(winner_name, amt)

        if self._on_play_sfx is not None:
            if leveled_up or halls_looped:
                await self._on_play_sfx("level_up", 1.0, False)
            if shatter_events:
                await self._on_play_sfx("shatter", 1.0, False)

        event_kind: Optional[str] = None
        if leveled_up or halls_looped:
            event_kind = "level_up"
        elif shatter_events:
            event_kind = "shatter"
        hud_payload = await self.get_hud_payload(event_kind=event_kind)
        if self._on_bestiary_update is not None:
            await self._on_bestiary_update(hud_payload)

        return {
            "ok": True,
            "xp": bar_add,
            "leveled_up": leveled_up,
            "halls_looped": halls_looped,
            "level_up_info": level_up_info,
            "shatter_events": shatter_events,
        }

    def _march_badge(
        self, username: str, state: dict[str, Any], cfg: dict[str, Any], now: int
    ) -> dict[str, Any]:
        key = (username or "").strip().lower()
        window = max(60, int(cfg.get("heat_window_sec", 900) or 900))
        events = self._prune_heat(list(state.get("heat_events") or []), now, window)
        hscores, hdmap = self._heat_scores(events)
        heat_leader, heat_xp = self._leader_from_scores(hscores, hdmap)
        is_heat = bool(heat_leader and heat_xp > 0 and heat_leader.lower() == key)

        ranked = self._eligible_sprint_ranked(state)
        sprint_rank = 0
        for idx, (rk, _, _) in enumerate(ranked[:3], 1):
            if rk == key:
                sprint_rank = idx
                break

        badge = ""
        if is_heat:
            badge = "heat"
        elif sprint_rank == 1:
            badge = "gold"
        elif sprint_rank == 2:
            badge = "silver"
        elif sprint_rank == 3:
            badge = "bronze"
        return {
            "heat_leader": is_heat,
            "sprint_rank": sprint_rank,
            "badge": badge,
            "crowned": bool(badge),
        }

    async def reset_session(self) -> dict[str, Any]:
        await self._save_state(copy.deepcopy(DEFAULT_BESTIARY_STATE))
        await self.db.set_bestiary_value("summon_events", [])
        hud = await self.get_hud_payload()
        if self._on_bestiary_update is not None:
            await self._on_bestiary_update(hud)
        return hud

    async def get_hud_payload(self, *, event_kind: Optional[str] = None) -> dict[str, Any]:
        """Build WIRE_CONTRACT §1.1 `bestiary_update` payload."""
        cfg = await self.get_config()
        state = await self._load_state()
        now = int(time.time())
        level = int(state["level"])
        entry = self._level_entry(level, cfg)
        zone = str(entry.get("zone") or f"Level {level}")
        thresh = max(0, int(entry.get("bar_threshold", 0) or 0))

        ranked = self._eligible_sprint_ranked(state)
        sprint_top = [
            {"rank": idx, "username": disp, "xp": xp}
            for idx, (_, disp, xp) in enumerate(ranked[:5], 1)
        ]
        sprint_has = bool(ranked)
        sprint_user = ranked[0][1] if ranked else ""
        sprint_xp = ranked[0][2] if ranked else 0

        window = max(60, int(cfg.get("heat_window_sec", 900) or 900))
        events = self._prune_heat(list(state.get("heat_events") or []), now, window)
        hscores, hdmap = self._heat_scores(events)
        heat_user, heat_xp = self._leader_from_scores(hscores, hdmap)

        se = cfg.get("shatter_event") or {}
        duration = max(5, int(se.get("duration_sec", 60) or 60))
        last_shatter_ts = int(state.get("last_shatter_ts", 0) or 0)
        active_until = (last_shatter_ts + duration) if (last_shatter_ts + duration) > now else 0

        hall_out = [
            {
                "level": int(h.get("level", 1)),
                "zone": str(h.get("zone") or ""),
                "user": str(h.get("user") or ""),
                "xp": int(h.get("xp", 0)),
            }
            for h in (state.get("hall_of_fame") or [])
        ]

        return {
            "level": level,
            "zone": zone,
            "bar_xp": int(state["bar_xp"]),
            "bar_threshold": thresh,
            "last_level_up_ts": int(state.get("last_level_up_ts", 0) or 0),
            "event_kind": event_kind,
            "unlocked_monsters": self.unlocked_monsters(level, cfg),
            "sprint": {
                "has_leader": sprint_has,
                "username": sprint_user,
                "xp": sprint_xp,
                "top": sprint_top,
            },
            "heat": {
                "has_leader": bool(heat_user and heat_xp > 0),
                "username": heat_user,
                "xp": heat_xp,
                "window_sec": window,
            },
            "hall_of_fame": hall_out,
            "shatter": {
                "enabled": bool(se.get("enabled", True)),
                "pip_fractions": _pip_fractions(int(entry.get("pip_count", 3) or 0)),
                "claimed": [int(x) for x in (state.get("shatter_claimed_pips") or [])],
                "last_shatter_seq": int(state.get("last_shatter_seq", 0) or 0),
                "active_until_ts": active_until,
            },
        }
