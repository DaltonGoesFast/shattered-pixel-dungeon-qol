"""Timed free promos, 2x points timer, and global spend toggle backed by SQLite active_promos."""
from __future__ import annotations

import time
from typing import Any, Awaitable, Callable, Optional

from hub.app.db import HubDatabase


class PromoService:
    """Owns free promos, default_free_minutes, double-points countdown, and spend_enabled."""

    def __init__(
        self,
        db: HubDatabase,
        *,
        on_promo_change: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_spend_change: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self.db = db
        self._on_promo_change = on_promo_change
        self._on_spend_change = on_spend_change

    async def get_spend_enabled(self) -> bool:
        g = await self.db.get_promo_globals()
        return bool(g.get("spend_enabled", True))

    async def set_spend_enabled(self, enabled: bool) -> dict[str, Any]:
        g = await self.db.set_promo_globals({"spend_enabled": bool(enabled)})
        payload = {"enabled": bool(g["spend_enabled"])}
        if self._on_spend_change is not None:
            await self._on_spend_change(payload)
        return payload

    async def toggle_spend_enabled(self) -> dict[str, Any]:
        cur = await self.get_spend_enabled()
        return await self.set_spend_enabled(not cur)

    async def get_default_free_minutes(self) -> int:
        g = await self.db.get_promo_globals()
        return max(1, min(1440, int(g.get("default_free_minutes", 5) or 5)))

    async def set_default_free_minutes(self, minutes: int) -> dict[str, Any]:
        clamped = max(1, min(1440, int(minutes)))
        await self.db.set_promo_globals({"default_free_minutes": clamped})
        state = await self.get_promo_state()
        if self._on_promo_change is not None:
            await self._on_promo_change(state)
        return state

    async def is_double_points_active(self, now_ts: Optional[int] = None) -> bool:
        now = int(now_ts if now_ts is not None else time.time())
        g = await self.db.get_promo_globals()
        end_ts = int(g.get("double_points_until_ts", 0) or 0)
        return end_ts > now

    async def start_double_points(self, minutes: int) -> dict[str, Any]:
        mins = max(1, min(120, int(minutes)))
        end_ts = int(time.time()) + mins * 60
        await self.db.set_promo_globals({"double_points_until_ts": end_ts})
        state = await self.get_promo_state()
        if self._on_promo_change is not None:
            await self._on_promo_change(state)
        return state

    async def extend_double_points(self, seconds: int) -> dict[str, Any]:
        secs = max(1, int(seconds))
        now = int(time.time())
        g = await self.db.get_promo_globals()
        cur_end = int(g.get("double_points_until_ts", 0) or 0)
        new_end = max(now, cur_end) + secs
        await self.db.set_promo_globals({"double_points_until_ts": new_end})
        state = await self.get_promo_state()
        if self._on_promo_change is not None:
            await self._on_promo_change(state)
        return state

    async def stop_double_points(self) -> dict[str, Any]:
        await self.db.set_promo_globals({"double_points_until_ts": 0})
        state = await self.get_promo_state()
        if self._on_promo_change is not None:
            await self._on_promo_change(state)
        return state

    async def is_cost_free(self, cost_key: str, now_ts: Optional[int] = None) -> bool:
        key = (cost_key or "").strip()
        if not key:
            return False
        now = int(now_ts if now_ts is not None else time.time())
        promos = await self.db.get_free_promos()
        end_ts = promos.get(key)
        return end_ts is not None and end_ts > now

    async def activate_free_promo(
        self,
        cost_key: str,
        *,
        minutes: Optional[int] = None,
        duration_sec: Optional[int] = None,
        extend: bool = True,
    ) -> dict[str, Any]:
        key = (cost_key or "").strip()
        if not key:
            raise ValueError("cost_key is required")
        now = int(time.time())
        if duration_sec is not None:
            secs = max(1, int(duration_sec))
        else:
            mins = (
                max(1, min(1440, int(minutes)))
                if minutes is not None
                else await self.get_default_free_minutes()
            )
            secs = mins * 60
        promos = await self.db.get_free_promos()
        prev_end = promos.get(key, 0) if extend else 0
        new_end = max(now, prev_end) + secs
        await self.db.set_free_promo(key, new_end)
        state = await self.get_promo_state()
        if self._on_promo_change is not None:
            await self._on_promo_change(state)
        return state

    async def extend_free_keys(self, cost_keys: list[str], duration_sec: int) -> dict[str, int]:
        """Extend multiple cost keys atomically (used by Bestiary Shatter Events)."""
        now = int(time.time())
        secs = max(1, int(duration_sec or 60))
        promos = await self.db.get_free_promos()
        ends: dict[str, int] = {}
        for raw_key in cost_keys:
            k = str(raw_key or "").strip()
            if not k:
                continue
            prev = int(promos.get(k, 0) or 0)
            new_end = max(now, prev) + secs
            await self.db.set_free_promo(k, new_end)
            ends[k] = new_end
        if ends and self._on_promo_change is not None:
            await self._on_promo_change(await self.get_promo_state())
        return ends

    async def cancel_free_promo(self, cost_key: str) -> dict[str, Any]:
        await self.db.delete_free_promo(cost_key.strip())
        state = await self.get_promo_state()
        if self._on_promo_change is not None:
            await self._on_promo_change(state)
        return state

    async def cancel_all_free_promos(self) -> dict[str, Any]:
        await self.db.clear_all_free_promos()
        state = await self.get_promo_state()
        if self._on_promo_change is not None:
            await self._on_promo_change(state)
        return state

    async def get_promo_state(self, now_ts: Optional[int] = None) -> dict[str, Any]:
        """Return WIRE_CONTRACT §1.1 `promo_state` payload."""
        now = int(now_ts if now_ts is not None else time.time())
        g = await self.db.get_promo_globals()
        raw_promos = await self.db.get_free_promos()
        active: list[dict[str, Any]] = []
        expired: list[str] = []
        for key, end_ts in sorted(raw_promos.items()):
            if end_ts > now:
                active.append({"key": key, "end_ts": int(end_ts)})
            else:
                expired.append(key)
        for k in expired:
            await self.db.delete_free_promo(k)

        dp_end = int(g.get("double_points_until_ts", 0) or 0)
        dp_active = dp_end > now
        dp_rem = max(0, dp_end - now) if dp_active else 0
        return {
            "active": active,
            "default_free_minutes": max(1, min(1440, int(g.get("default_free_minutes", 5) or 5))),
            "double_points": {
                "active": dp_active,
                "end_ts": dp_end if dp_active else 0,
                "seconds_remaining": dp_rem,
            },
        }
