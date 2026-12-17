"""General-purpose cross-platform (Twitch + YouTube) poll management for the Admin Dashboard."""
from __future__ import annotations

import asyncio
import logging
import time
import uuid
from typing import Any, Awaitable, Callable, Optional

from hub.app.db import HubDatabase

logger = logging.getLogger("hub.polls")

POLL_DURATION_DEFAULT_SEC = 60
POLL_DURATION_MIN_SEC = 15
POLL_DURATION_MAX_SEC = 1800
POLL_RESULT_GRACE_SEC = 15.0

TWITCH_TITLE_MAX = 60
TWITCH_OPTION_MAX = 25
YOUTUBE_TITLE_MAX = 100
YOUTUBE_OPTION_MAX = 35

SUPPORTED_POLL_PLATFORMS: tuple[str, ...] = ("twitch", "youtube")
FINISHED_PLATFORM_STATUSES: frozenset[str] = frozenset({"completed", "terminated", "archived"})


def _normalize_platforms(platforms: Optional[list[str]]) -> list[str]:
    if not platforms:
        return list(SUPPORTED_POLL_PLATFORMS)
    out: list[str] = []
    for raw in platforms:
        p = str(raw or "").strip().lower()
        if p in SUPPORTED_POLL_PLATFORMS and p not in out:
            out.append(p)
    return out or list(SUPPORTED_POLL_PLATFORMS)


def _recompute_option_votes(poll: dict[str, Any]) -> int:
    """Recompute each option's combined votes from per-platform tallies. Returns total combined votes."""
    options = poll.get("options") or []
    grand_total = 0
    for opt in options:
        if not isinstance(opt, dict):
            continue
        pv = opt.get("platform_votes")
        if not isinstance(pv, dict):
            pv = {}
            opt["platform_votes"] = pv
        total = 0
        for val in pv.values():
            try:
                total += max(0, int(val or 0))
            except (TypeError, ValueError):
                pass
        opt["votes"] = total
        grand_total += total
    return grand_total


class CustomPollService:
    """Manages ad-hoc Twitch + YouTube polls started from the Admin Dashboard."""

    def __init__(
        self,
        db: HubDatabase,
        *,
        on_poll_create: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_poll_end: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_announce: Optional[Callable[[str, str], Awaitable[None]]] = None,
        is_other_poll_active: Optional[Callable[[], Awaitable[bool]]] = None,
        result_grace_sec: float = POLL_RESULT_GRACE_SEC,
        schedule_timers: bool = True,
    ):
        self.db = db
        self._on_poll_create = on_poll_create
        self._on_poll_end = on_poll_end
        self._on_announce = on_announce
        self._is_other_poll_active = is_other_poll_active
        self._result_grace_sec = max(0.0, float(result_grace_sec))
        self._schedule_timers = bool(schedule_timers)

        self._lock = asyncio.Lock()
        self._yt_end_task: Optional[asyncio.Task[None]] = None
        self._fallback_task: Optional[asyncio.Task[None]] = None

    async def stop(self) -> None:
        """Cancel any pending poll timers cleanly on shutdown."""
        self._cancel_timers()

    def _cancel_timers(self) -> None:
        current = asyncio.current_task()
        for attr in ("_yt_end_task", "_fallback_task"):
            task = getattr(self, attr, None)
            setattr(self, attr, None)
            if task is not None and task is not current and not task.done():
                task.cancel()

    def _arm_timers(self, poll_id: str, duration_sec: int, platforms: list[str]) -> None:
        self._cancel_timers()
        if not self._schedule_timers:
            return
        try:
            loop = asyncio.get_running_loop()
        except RuntimeError:
            return

        if "youtube" in platforms and self._on_poll_end is not None:
            self._yt_end_task = loop.create_task(
                self._youtube_end_timer(poll_id, float(duration_sec)),
                name=f"custom_poll_yt_end_{poll_id}",
            )

        fallback_delay = float(duration_sec) + self._result_grace_sec
        self._fallback_task = loop.create_task(
            self._fallback_finalize_timer(poll_id, fallback_delay),
            name=f"custom_poll_fallback_{poll_id}",
        )

    async def _youtube_end_timer(self, poll_id: str, delay_sec: float) -> None:
        try:
            if delay_sec > 0:
                await asyncio.sleep(delay_sec)
            should_end = False
            async with self._lock:
                st = await self._load()
                poll = st.get("poll")
                if not st["poll_active"] or not poll or poll.get("poll_id") != poll_id:
                    return
                yt_state = (poll.get("platforms") or {}).get("youtube") or {}
                if yt_state.get("requested") and yt_state.get("status") in ("pending", "created"):
                    should_end = True
            if should_end and self._on_poll_end is not None:
                await self._on_poll_end({"poll_id": poll_id, "platforms": ["youtube"]})
        except asyncio.CancelledError:
            return
        except Exception:
            logger.exception("Error in YouTube custom poll end timer for %s", poll_id)

    async def _fallback_finalize_timer(self, poll_id: str, delay_sec: float) -> None:
        try:
            if delay_sec > 0:
                await asyncio.sleep(delay_sec)
            await self.finalize_poll(expected_poll_id=poll_id, end_native=True, reason="timeout")
        except asyncio.CancelledError:
            return
        except Exception:
            logger.exception("Error in custom poll fallback finalize timer for %s", poll_id)

    async def _load(self) -> dict[str, Any]:
        raw = await self.db.get_counter("custom_poll_state")
        if not isinstance(raw, dict):
            raw = {}
        return {
            "poll_active": bool(raw.get("poll_active", False)),
            "poll": raw.get("poll") if isinstance(raw.get("poll"), dict) else None,
            "last_result": raw.get("last_result") if isinstance(raw.get("last_result"), dict) else None,
        }

    async def _save(self, state: dict[str, Any]) -> None:
        await self.db.set_counter("custom_poll_state", state)

    async def get_state(self) -> dict[str, Any]:
        return await self._load()

    async def is_active(self) -> bool:
        st = await self._load()
        return bool(st["poll_active"] and st.get("poll"))

    async def start_poll(
        self,
        *,
        title: str,
        options: list[str],
        duration_sec: int = POLL_DURATION_DEFAULT_SEC,
        platforms: Optional[list[str]] = None,
        channel_points_per_vote: int = 0,
        announce_winner: bool = True,
        trigger: str = "admin",
        force: bool = False,
    ) -> tuple[bool, dict[str, Any]]:
        req_platforms = _normalize_platforms(platforms)
        want_twitch = "twitch" in req_platforms
        want_youtube = "youtube" in req_platforms

        poll_title = (title or "").strip()
        if not poll_title:
            return False, {"error": "Poll title is required."}
        max_title = TWITCH_TITLE_MAX if want_twitch else YOUTUBE_TITLE_MAX
        if len(poll_title) > max_title:
            return False, {
                "error": f"Poll title is too long ({len(poll_title)}/{max_title} chars)."
            }

        max_opts = 4 if want_youtube else 5
        max_opt_len = TWITCH_OPTION_MAX if want_twitch else YOUTUBE_OPTION_MAX
        clean_opts: list[str] = []
        seen_lower: set[str] = set()
        for raw_opt in options or []:
            opt = str(raw_opt or "").strip()
            if not opt:
                continue
            if len(opt) > max_opt_len:
                return False, {
                    "error": f"Option '{opt}' is too long ({len(opt)}/{max_opt_len} chars)."
                }
            key = opt.lower()
            if key in seen_lower:
                return False, {"error": f"Duplicate poll option: '{opt}'."}
            seen_lower.add(key)
            clean_opts.append(opt)

        if len(clean_opts) < 2:
            return False, {"error": "At least 2 poll options are required."}
        if len(clean_opts) > max_opts:
            return False, {
                "error": f"At most {max_opts} options are allowed for the selected platforms."
            }

        try:
            dur = int(duration_sec)
        except (TypeError, ValueError):
            dur = POLL_DURATION_DEFAULT_SEC
        dur = max(POLL_DURATION_MIN_SEC, min(POLL_DURATION_MAX_SEC, dur))
        cp_per_vote = max(0, int(channel_points_per_vote or 0))

        if self._is_other_poll_active is not None and not force:
            if await self._is_other_poll_active():
                return False, {
                    "error": "A Hero Name poll is currently active. Finalize it before starting a custom poll."
                }

        async with self._lock:
            st = await self._load()
            if st["poll_active"] and st.get("poll") and not force:
                return False, {
                    "error": "A custom poll is already active. End it first.",
                    "poll": st["poll"],
                }

            now = int(time.time())
            poll_id = f"cpoll-{uuid.uuid4().hex[:8]}"
            platform_map: dict[str, dict[str, Any]] = {}
            for plat in SUPPORTED_POLL_PLATFORMS:
                requested = plat in req_platforms
                platform_map[plat] = {
                    "requested": requested,
                    "status": "pending" if requested else "skipped",
                    "platform_poll_id": "",
                    "total_votes": 0,
                    "error": "",
                    "updated_ts": now,
                }

            poll: dict[str, Any] = {
                "poll_id": poll_id,
                "title": poll_title,
                "started_ts": now,
                "ends_ts": now + dur,
                "duration_sec": dur,
                "announce_winner": bool(announce_winner),
                "channel_points_per_vote": cp_per_vote,
                "trigger": str(trigger or "admin"),
                "options": [
                    {
                        "text": opt,
                        "votes": 0,
                        "platform_votes": {p: 0 for p in SUPPORTED_POLL_PLATFORMS},
                    }
                    for opt in clean_opts
                ],
                "platforms": platform_map,
                "native_dispatched": bool(self._on_poll_create is not None),
            }
            st["poll_active"] = True
            st["poll"] = poll
            await self._save(st)

            if self._on_poll_create is not None:
                self._arm_timers(poll_id, dur, req_platforms)

        if self._on_poll_create is not None:
            await self._on_poll_create(
                {
                    "poll_id": poll["poll_id"],
                    "title": poll["title"],
                    "options": clean_opts,
                    "duration_sec": dur,
                    "platforms": req_platforms,
                    "channel_points_per_vote": cp_per_vote,
                }
            )

        await self.db.append_audit(
            category="poll",
            source=str(trigger or "admin"),
            event_type="custom_poll_started",
            summary=f"Started poll '{poll['title']}' ({poll['poll_id']}): {', '.join(clean_opts)}",
            payload={
                "poll_id": poll["poll_id"],
                "title": poll["title"],
                "options": clean_opts,
                "platforms": req_platforms,
                "duration_sec": dur,
                "announce_winner": bool(announce_winner),
            },
        )
        return True, poll

    def _matches_active_poll(self, poll: dict[str, Any], payload: dict[str, Any]) -> tuple[bool, str]:
        incoming_id = str(payload.get("poll_id") or "").strip()
        if incoming_id and incoming_id != str(poll.get("poll_id") or ""):
            return False, "poll_id_mismatch"

        incoming_title = str(payload.get("title") or "").strip()
        poll_title = str(poll.get("title") or "").strip()
        if not incoming_id and incoming_title and incoming_title.lower() != poll_title.lower():
            return False, "title_mismatch"

        return True, ""

    def _apply_platform_choices(
        self, poll: dict[str, Any], platform: str, choices: Any
    ) -> tuple[int, int]:
        if not isinstance(choices, list):
            return 0, 0
        options = poll.get("options") or []
        by_text: dict[str, dict[str, Any]] = {}
        for opt in options:
            if isinstance(opt, dict):
                tkey = str(opt.get("text") or "").strip().lower()
                if tkey:
                    by_text[tkey] = opt

        matched = 0
        total = 0
        for row in choices:
            if not isinstance(row, dict):
                continue
            text = str(row.get("text") or row.get("title") or row.get("name") or "").strip().lower()
            if not text or text not in by_text:
                continue
            try:
                votes = max(0, int(row.get("votes", 0) or 0))
            except (TypeError, ValueError):
                votes = 0
            opt = by_text[text]
            pv = opt.setdefault("platform_votes", {})
            pv[platform] = votes
            matched += 1
            total += votes

        if matched > 0:
            _recompute_option_votes(poll)
        return matched, total

    def _all_active_platforms_finished(self, poll: dict[str, Any]) -> bool:
        platforms = poll.get("platforms") or {}
        has_finished = False
        for plat in SUPPORTED_POLL_PLATFORMS:
            info = platforms.get(plat) or {}
            if not info.get("requested"):
                continue
            status = str(info.get("status") or "pending").strip().lower()
            if status in ("pending", "created"):
                return False
            if status in FINISHED_PLATFORM_STATUSES:
                has_finished = True
        return has_finished

    async def handle_poll_status(self, payload: dict[str, Any]) -> dict[str, Any]:
        platform = str(payload.get("platform") or "").strip().lower()
        status = str(payload.get("status") or "").strip().lower()
        if platform not in SUPPORTED_POLL_PLATFORMS:
            return {"ok": True, "ignored": True, "reason": "unknown_platform"}
        if status not in ("created", "failed", "unavailable", "ended"):
            return {"ok": True, "ignored": True, "reason": "unknown_status"}

        should_finalize_id: Optional[str] = None
        async with self._lock:
            st = await self._load()
            poll = st.get("poll")
            if not st["poll_active"] or not poll:
                return {"ok": True, "ignored": True, "reason": "no_active_poll"}

            matched, reason = self._matches_active_poll(poll, payload)
            if not matched:
                return {"ok": True, "ignored": True, "reason": reason}

            platforms = poll.setdefault("platforms", {})
            entry = platforms.setdefault(
                platform,
                {
                    "requested": True,
                    "status": "pending",
                    "platform_poll_id": "",
                    "total_votes": 0,
                    "error": "",
                    "updated_ts": int(time.time()),
                },
            )
            cur_status = str(entry.get("status") or "").strip().lower()
            if cur_status not in FINISHED_PLATFORM_STATUSES:
                if status == "ended" and cur_status in ("pending", "created"):
                    entry["end_requested"] = True
                else:
                    entry["status"] = status
            ppid = str(payload.get("platform_poll_id") or "").strip()
            if ppid:
                entry["platform_poll_id"] = ppid
            err = str(payload.get("error") or "").strip()
            if err:
                entry["error"] = err
            entry["updated_ts"] = int(time.time())
            await self._save(st)

            if self._all_active_platforms_finished(poll):
                should_finalize_id = str(poll.get("poll_id") or "")

        if should_finalize_id:
            ok_fin, fin_data = await self.finalize_poll(
                expected_poll_id=should_finalize_id,
                end_native=False,
                reason="all_platforms_complete",
            )
            return {
                "ok": True,
                "platform": platform,
                "status": status,
                "finalized": ok_fin,
                "result": fin_data,
            }

        return {"ok": True, "platform": platform, "status": status, "finalized": False}

    async def handle_poll_update(self, payload: dict[str, Any]) -> dict[str, Any]:
        platform = str(payload.get("platform") or "").strip().lower()
        if platform not in SUPPORTED_POLL_PLATFORMS:
            return {"ok": True, "ignored": True, "reason": "unknown_platform"}

        async with self._lock:
            st = await self._load()
            poll = st.get("poll")
            if not st["poll_active"] or not poll:
                return {"ok": True, "ignored": True, "reason": "no_active_poll"}

            matched, reason = self._matches_active_poll(poll, payload)
            if not matched:
                return {"ok": True, "ignored": True, "reason": reason}

            choices = payload.get("choices") or []
            matched_n, tallied = self._apply_platform_choices(poll, platform, choices)
            if choices and matched_n == 0 and not str(payload.get("poll_id") or "").strip():
                return {"ok": True, "ignored": True, "reason": "choices_mismatch"}

            platforms = poll.setdefault("platforms", {})
            entry = platforms.setdefault(platform, {"requested": True, "status": "created"})
            if str(entry.get("status") or "") not in FINISHED_PLATFORM_STATUSES:
                entry["status"] = "created"
            ppid = str(payload.get("platform_poll_id") or "").strip()
            if ppid:
                entry["platform_poll_id"] = ppid
            reported_total = payload.get("total_votes")
            entry["total_votes"] = (
                max(tallied, int(reported_total or 0)) if reported_total is not None else tallied
            )
            entry["updated_ts"] = int(time.time())
            await self._save(st)

            return {
                "ok": True,
                "platform": platform,
                "matched_choices": matched_n,
                "total_votes": entry["total_votes"],
            }

    async def handle_poll_result(self, payload: dict[str, Any]) -> dict[str, Any]:
        platform = str(payload.get("platform") or "").strip().lower()
        if platform not in SUPPORTED_POLL_PLATFORMS:
            return {"ok": True, "ignored": True, "reason": "unknown_platform"}

        raw_status = str(payload.get("status") or "completed").strip().lower()
        final_status = raw_status if raw_status in FINISHED_PLATFORM_STATUSES else "completed"

        should_finalize_id: Optional[str] = None
        matched_n = 0
        tallied = 0
        async with self._lock:
            st = await self._load()
            poll = st.get("poll")
            if not st["poll_active"] or not poll:
                return {"ok": True, "ignored": True, "reason": "no_active_poll"}

            matched, reason = self._matches_active_poll(poll, payload)
            if not matched:
                return {"ok": True, "ignored": True, "reason": reason}

            choices = payload.get("choices") or []
            matched_n, tallied = self._apply_platform_choices(poll, platform, choices)
            if choices and matched_n == 0 and not str(payload.get("poll_id") or "").strip():
                return {"ok": True, "ignored": True, "reason": "choices_mismatch"}

            platforms = poll.setdefault("platforms", {})
            entry = platforms.setdefault(platform, {"requested": True, "status": final_status})
            entry["status"] = final_status
            ppid = str(payload.get("platform_poll_id") or "").strip()
            if ppid:
                entry["platform_poll_id"] = ppid
            reported_total = payload.get("total_votes")
            entry["total_votes"] = (
                max(tallied, int(reported_total or 0)) if reported_total is not None else tallied
            )
            entry["updated_ts"] = int(time.time())
            await self._save(st)

            if self._all_active_platforms_finished(poll):
                should_finalize_id = str(poll.get("poll_id") or "")

        if should_finalize_id:
            ok_fin, fin_data = await self.finalize_poll(
                expected_poll_id=should_finalize_id,
                end_native=False,
                reason="all_platforms_complete",
            )
            return {
                "ok": True,
                "platform": platform,
                "status": final_status,
                "matched_choices": matched_n,
                "total_votes": tallied,
                "finalized": ok_fin,
                "result": fin_data,
            }

        return {
            "ok": True,
            "platform": platform,
            "status": final_status,
            "matched_choices": matched_n,
            "total_votes": tallied,
            "finalized": False,
        }

    def _format_announcement(self, result: dict[str, Any]) -> str:
        title = result["title"]
        total_votes = int(result.get("total_votes") or 0)
        winners = list(result.get("winners") or [])
        top_votes = int(result.get("top_votes") or 0)

        if total_votes <= 0 or not winners:
            return f'Poll ended: "{title}" — no votes cast.'
        if len(winners) > 1:
            joined = " & ".join(winners)
            return (
                f'Poll ended: "{title}" — Tie between {joined} '
                f"({top_votes} votes each, {total_votes} total)!"
            )
        pct = round((top_votes / total_votes) * 100)
        return (
            f'Poll winner for "{title}": {winners[0]} '
            f"({top_votes}/{total_votes} votes, {pct}%)!"
        )

    async def finalize_poll(
        self,
        *,
        expected_poll_id: Optional[str] = None,
        end_native: bool = True,
        reason: str = "manual",
        announce_override: Optional[bool] = None,
    ) -> tuple[bool, dict[str, Any]]:
        end_payload: Optional[dict[str, Any]] = None
        announce_platform = "both"
        should_announce = False

        async with self._lock:
            st = await self._load()
            poll = st.get("poll")
            if not poll or not st["poll_active"]:
                return False, {"error": "No active poll to end."}
            poll_id = str(poll.get("poll_id") or "")
            if expected_poll_id and poll_id != expected_poll_id:
                return False, {"error": "Poll already ended or superseded."}

            self._cancel_timers()
            options = poll.get("options") or []
            if not options:
                st["poll_active"] = False
                st["poll"] = None
                await self._save(st)
                return False, {"error": "Poll had no options."}

            total_votes = _recompute_option_votes(poll)
            platforms = poll.get("platforms") or {}

            requested_plats: list[str] = []
            for plat in SUPPORTED_POLL_PLATFORMS:
                info = platforms.get(plat) or {}
                if info.get("requested"):
                    requested_plats.append(plat)

            if len(requested_plats) == 1:
                announce_platform = requested_plats[0]
            else:
                announce_platform = "both"

            if end_native and self._on_poll_end is not None:
                open_plats: list[str] = []
                tw_poll_id = ""
                for plat in SUPPORTED_POLL_PLATFORMS:
                    info = platforms.get(plat) or {}
                    if info.get("requested") and str(info.get("status") or "") in ("pending", "created"):
                        open_plats.append(plat)
                        if plat == "twitch":
                            tw_poll_id = str(info.get("platform_poll_id") or "")
                if open_plats:
                    end_payload = {
                        "poll_id": poll_id,
                        "platforms": open_plats,
                        "twitch_poll_id": tw_poll_id,
                    }

            top_votes = max(int(o.get("votes", 0)) for o in options)
            if total_votes > 0:
                winners = [str(o.get("text") or "") for o in options if int(o.get("votes", 0)) == top_votes]
            else:
                winners = []

            should_announce = (
                bool(announce_override)
                if announce_override is not None
                else bool(poll.get("announce_winner", True))
            )

            result: dict[str, Any] = {
                "poll_id": poll_id,
                "title": str(poll.get("title") or ""),
                "winner": winners[0] if len(winners) == 1 else (winners[0] if winners else None),
                "winners": winners,
                "is_tie": len(winners) > 1,
                "top_votes": top_votes,
                "total_votes": total_votes,
                "reason": str(reason or "manual"),
                "ended_ts": int(time.time()),
                "announced": False,
                "announcement_text": "",
                "platforms": platforms,
                "options": [
                    {
                        "text": str(o.get("text") or ""),
                        "votes": int(o.get("votes", 0)),
                        "platform_votes": dict(o.get("platform_votes") or {}),
                    }
                    for o in options
                ],
            }
            announcement_text = self._format_announcement(result)
            result["announcement_text"] = announcement_text
            if should_announce and self._on_announce is not None:
                result["announced"] = True

            st["poll_active"] = False
            st["poll"] = None
            st["last_result"] = result
            await self._save(st)

        if end_payload is not None and self._on_poll_end is not None:
            try:
                await self._on_poll_end(end_payload)
            except Exception:
                logger.exception("Failed sending poll_end for custom poll %s", result["poll_id"])

        if should_announce and self._on_announce is not None:
            try:
                await self._on_announce(announce_platform, result["announcement_text"])
            except Exception:
                logger.exception("Failed announcing custom poll result for %s", result["poll_id"])

        await self.db.append_audit(
            category="poll",
            source=str(reason or "manual"),
            event_type="custom_poll_ended",
            summary=result["announcement_text"],
            payload={
                "poll_id": result["poll_id"],
                "title": result["title"],
                "winners": result["winners"],
                "is_tie": result["is_tie"],
                "total_votes": result["total_votes"],
                "announced": result["announced"],
            },
        )
        return True, result
