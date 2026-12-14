"""Hero naming pot, blocklist validation, and native cross-platform post-Goo poll management."""
from __future__ import annotations

import asyncio
import logging
import random
import re
import time
import uuid
from typing import Any, Awaitable, Callable, Optional

from hub.app.db import HubDatabase

logger = logging.getLogger("hub.hero_name")

NAME_MAX_LEN = 12
NAME_CHARSET_RE = re.compile(r"^[A-Za-z0-9 '\-]+$")
POLL_TITLE = "Name the hero"
POLL_DURATION_SEC = 60
POLL_RESULT_GRACE_SEC = 15.0
SUPPORTED_POLL_PLATFORMS: tuple[str, ...] = ("twitch", "youtube")
FINISHED_PLATFORM_STATUSES: frozenset[str] = frozenset({"completed", "terminated", "archived"})
INACTIVE_PLATFORM_STATUSES: frozenset[str] = frozenset({"failed", "unavailable", "skipped"})


def _normalize_platforms(platforms: Optional[list[str]]) -> list[str]:
    if not platforms:
        return list(SUPPORTED_POLL_PLATFORMS)
    out: list[str] = []
    for raw in platforms:
        p = str(raw or "").strip().lower()
        if p in SUPPORTED_POLL_PLATFORMS and p not in out:
            out.append(p)
    return out or list(SUPPORTED_POLL_PLATFORMS)


def _recompute_option_votes(poll: dict[str, Any]) -> None:
    """Recompute each option's combined votes from per-platform tallies + local votes."""
    options = poll.get("options") or []
    voters = poll.get("voters") if isinstance(poll.get("voters"), dict) else {}
    local_counts: dict[int, int] = {}
    for choice_idx in voters.values():
        try:
            idx = int(choice_idx)
        except (TypeError, ValueError):
            continue
        if 1 <= idx <= len(options):
            local_counts[idx] = local_counts.get(idx, 0) + 1

    for i, opt in enumerate(options):
        if not isinstance(opt, dict):
            continue
        pv = opt.get("platform_votes")
        if not isinstance(pv, dict):
            pv = {}
            opt["platform_votes"] = pv
        native_total = 0
        for val in pv.values():
            try:
                native_total += max(0, int(val or 0))
            except (TypeError, ValueError):
                pass
        opt["votes"] = native_total + local_counts.get(i + 1, 0)


class HeroNameService:
    """Manages viewer !name submissions, blocklist filtering, and native Twitch+YouTube polls."""

    def __init__(
        self,
        db: HubDatabase,
        *,
        bot_username: str = "daltongoesslow",
        on_poll_create: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_poll_end: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_set_hero_name: Optional[Callable[[str], Awaitable[dict[str, Any]]]] = None,
        on_announce: Optional[Callable[[str], Awaitable[None]]] = None,
        on_companion_event: Optional[Callable[[str, dict[str, Any]], Awaitable[None]]] = None,
        result_grace_sec: float = POLL_RESULT_GRACE_SEC,
        schedule_timers: bool = True,
    ):
        self.db = db
        self.bot_username = bot_username.strip().lower()
        self._on_poll_create = on_poll_create
        self._on_poll_end = on_poll_end
        self._on_set_hero_name = on_set_hero_name
        self._on_announce = on_announce
        self._on_companion_event = on_companion_event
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
                name=f"hero_name_yt_end_{poll_id}",
            )

        fallback_delay = float(duration_sec) + self._result_grace_sec
        self._fallback_task = loop.create_task(
            self._fallback_finalize_timer(poll_id, fallback_delay),
            name=f"hero_name_fallback_{poll_id}",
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
            logger.exception("Error in YouTube poll end timer for %s", poll_id)

    async def _fallback_finalize_timer(self, poll_id: str, delay_sec: float) -> None:
        try:
            if delay_sec > 0:
                await asyncio.sleep(delay_sec)
            await self.finalize_poll(expected_poll_id=poll_id, end_native=True, reason="timeout")
        except asyncio.CancelledError:
            return
        except Exception:
            logger.exception("Error in hero name poll fallback finalize timer for %s", poll_id)

    async def _load(self) -> dict[str, Any]:
        raw = await self.db.get_counter("hero_name_state")
        if not isinstance(raw, dict):
            raw = {}
        return {
            "current": str(raw.get("current") or ""),
            "poll_active": bool(raw.get("poll_active", False)),
            "poll": raw.get("poll") if isinstance(raw.get("poll"), dict) else None,
            "pot": raw.get("pot") if isinstance(raw.get("pot"), dict) else {},
            "winners": list(raw.get("winners") or []),
            "blocklist": [str(w).strip().lower() for w in (raw.get("blocklist") or []) if str(w).strip()],
            "last_result": raw.get("last_result") if isinstance(raw.get("last_result"), dict) else None,
        }

    async def _save(self, state: dict[str, Any]) -> None:
        await self.db.set_counter("hero_name_state", state)

    async def get_summary(self) -> dict[str, Any]:
        st = await self._load()
        return {
            "current": st["current"],
            "poll_active": st["poll_active"],
        }

    async def get_full_state(self) -> dict[str, Any]:
        return await self._load()

    async def get_blocklist(self) -> list[str]:
        return (await self._load())["blocklist"]

    async def set_blocklist(self, words: list[str]) -> list[str]:
        st = await self._load()
        st["blocklist"] = sorted({str(w).strip().lower() for w in words if str(w).strip()})
        await self._save(st)
        return st["blocklist"]

    def validate_name(self, raw: str, blocklist: list[str]) -> tuple[bool, str]:
        name = (raw or "").strip()
        name = name.replace("\n", " ").replace("\r", " ").replace("\t", " ")
        name = re.sub(r" +", " ", name)
        if not name:
            return False, "empty"
        if len(name) > NAME_MAX_LEN:
            return False, "too_long"
        if not NAME_CHARSET_RE.match(name):
            return False, "charset"
        lower = name.lower()
        for bad in blocklist:
            if bad and bad in lower:
                return False, "blocklist"
        return True, name

    async def submit_name(self, username: str, raw_name: str) -> tuple[bool, str]:
        key = (username or "").strip().lower()
        if not key or key == self.bot_username:
            return False, "bot"
        st = await self._load()
        ok, cleaned = self.validate_name(raw_name, st["blocklist"])
        if not ok:
            return False, cleaned
        st["pot"][key] = {
            "name": cleaned,
            "username": username.strip(),
            "ts": int(time.time()),
        }
        await self._save(st)
        return True, cleaned

    async def eligible_entries(self) -> list[dict[str, str]]:
        st = await self._load()
        winners = {str(w).strip().lower() for w in st["winners"] if w}
        by_name: dict[str, dict[str, str]] = {}
        for key, row in st["pot"].items():
            ukey = str(key).strip().lower()
            if not ukey or ukey == self.bot_username or ukey in winners:
                continue
            if not isinstance(row, dict):
                continue
            ok, cleaned = self.validate_name(str(row.get("name") or ""), st["blocklist"])
            if not ok:
                continue
            nkey = cleaned.lower()
            if nkey in by_name:
                continue
            by_name[nkey] = {
                "username": str(row.get("username") or key).strip(),
                "username_key": ukey,
                "name": cleaned,
            }
        return list(by_name.values())

    async def start_poll(
        self,
        count: int = 4,
        *,
        duration_sec: int = POLL_DURATION_SEC,
        title: str = POLL_TITLE,
        platforms: Optional[list[str]] = None,
        trigger: str = "manual",
        dispatch_native: bool = True,
        channel_points_per_vote: int = 0,
        force: bool = False,
    ) -> tuple[bool, dict[str, Any]]:
        count = max(2, min(4, int(count or 4)))
        dur = max(15, min(1800, int(duration_sec or POLL_DURATION_SEC)))
        poll_title = (title or POLL_TITLE).strip() or POLL_TITLE
        req_platforms = _normalize_platforms(platforms)
        cp_per_vote = max(0, int(channel_points_per_vote or 0))

        async with self._lock:
            st = await self._load()
            if st["poll_active"] and st.get("poll") and not force:
                return False, {
                    "error": "A hero name poll is already active.",
                    "poll": st["poll"],
                }

            pool = await self.eligible_entries()
            if len(pool) < count:
                return False, {"error": f"Need at least {count} eligible names in pot (have {len(pool)})."}

            options = random.sample(pool, count)
            now = int(time.time())
            poll_id = f"poll-{uuid.uuid4().hex[:8]}"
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

            poll = {
                "poll_id": poll_id,
                "title": poll_title,
                "started_ts": now,
                "ends_ts": now + dur,
                "duration_sec": dur,
                "trigger": str(trigger or "manual"),
                "options": [
                    {
                        **opt,
                        "votes": 0,
                        "platform_votes": {p: 0 for p in SUPPORTED_POLL_PLATFORMS},
                    }
                    for opt in options
                ],
                "voters": {},
                "platforms": platform_map,
                "native_dispatched": bool(dispatch_native and self._on_poll_create is not None),
            }
            st["poll_active"] = True
            st["poll"] = poll
            await self._save(st)

            if dispatch_native and self._on_poll_create is not None:
                self._arm_timers(poll_id, dur, req_platforms)

        if dispatch_native and self._on_poll_create is not None:
            await self._on_poll_create(
                {
                    "poll_id": poll["poll_id"],
                    "title": poll["title"],
                    "options": [opt["name"] for opt in poll["options"]],
                    "duration_sec": dur,
                    "platforms": req_platforms,
                    "channel_points_per_vote": cp_per_vote,
                }
            )

        await self.db.append_audit(
            category="hero_name",
            source=str(trigger or "manual"),
            event_type="hero_name_poll_started",
            summary=f"Started hero name poll ({poll['poll_id']}): {', '.join(o['name'] for o in poll['options'])}",
            payload={
                "poll_id": poll["poll_id"],
                "trigger": poll["trigger"],
                "options": [o["name"] for o in poll["options"]],
                "platforms": req_platforms,
                "duration_sec": dur,
            },
        )
        return True, poll

    def _matches_active_poll(self, poll: dict[str, Any], payload: dict[str, Any]) -> tuple[bool, str]:
        incoming_id = str(payload.get("poll_id") or "").strip()
        if incoming_id and incoming_id != str(poll.get("poll_id") or ""):
            return False, "poll_id_mismatch"

        incoming_title = str(payload.get("title") or "").strip()
        poll_title = str(poll.get("title") or POLL_TITLE).strip()
        if not incoming_id and incoming_title and incoming_title.lower() != poll_title.lower():
            return False, "title_mismatch"

        return True, ""

    def _apply_platform_choices(
        self, poll: dict[str, Any], platform: str, choices: Any
    ) -> tuple[int, int]:
        """Apply a platform's choice tallies onto poll options. Returns (matched_count, total_votes)."""
        if not isinstance(choices, list):
            return 0, 0
        options = poll.get("options") or []
        by_name: dict[str, dict[str, Any]] = {}
        for opt in options:
            if isinstance(opt, dict):
                nkey = str(opt.get("name") or "").strip().lower()
                if nkey:
                    by_name[nkey] = opt

        matched = 0
        total = 0
        for row in choices:
            if not isinstance(row, dict):
                continue
            text = str(row.get("text") or row.get("title") or row.get("name") or "").strip().lower()
            if not text or text not in by_name:
                continue
            try:
                votes = max(0, int(row.get("votes", 0) or 0))
            except (TypeError, ValueError):
                votes = 0
            opt = by_name[text]
            pv = opt.setdefault("platform_votes", {})
            pv[platform] = votes
            matched += 1
            total += votes

        if matched > 0:
            _recompute_option_votes(poll)
        return matched, total

    def _all_active_platforms_finished(self, poll: dict[str, Any]) -> bool:
        """True once at least one platform completed and no requested platform is still pending/created."""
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
        """Process inbound `poll_status` from Streamer.bot (created/failed/unavailable/ended)."""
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
            # Never regress a completed platform back to created/ended
            if cur_status not in FINISHED_PLATFORM_STATUSES:
                if status == "ended" and cur_status in ("pending", "created"):
                    # Keep awaiting the platform's final poll_result (or fallback timer)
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
            return {"ok": True, "platform": platform, "status": status, "finalized": ok_fin, "result": fin_data}

        return {"ok": True, "platform": platform, "status": status, "finalized": False}

    async def handle_poll_update(self, payload: dict[str, Any]) -> dict[str, Any]:
        """Process inbound `poll_update` progress tallies from Twitch or YouTube."""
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
            entry["total_votes"] = max(tallied, int(reported_total or 0)) if reported_total is not None else tallied
            entry["updated_ts"] = int(time.time())
            await self._save(st)

            return {
                "ok": True,
                "platform": platform,
                "matched_choices": matched_n,
                "total_votes": entry["total_votes"],
            }

    async def handle_poll_result(self, payload: dict[str, Any]) -> dict[str, Any]:
        """Process inbound final `poll_result` from Twitch or YouTube; auto-finalize when all ready."""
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
            entry["total_votes"] = max(tallied, int(reported_total or 0)) if reported_total is not None else tallied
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

    async def record_vote(self, username: str, choice_index: int) -> tuple[bool, str]:
        async with self._lock:
            st = await self._load()
            poll = st.get("poll")
            if not st["poll_active"] or not poll:
                return False, "No active hero name poll."
            options = poll.get("options") or []
            if choice_index < 1 or choice_index > len(options):
                return False, f"Invalid choice (1-{len(options)})."
            key = (username or "").strip().lower()
            if not key:
                return False, "Missing username."
            voters = poll.setdefault("voters", {})
            voters[key] = choice_index
            _recompute_option_votes(poll)
            await self._save(st)
            return True, options[choice_index - 1]["name"]

    async def finalize_poll(
        self,
        *,
        expected_poll_id: Optional[str] = None,
        end_native: bool = True,
        reason: str = "manual",
    ) -> tuple[bool, dict[str, Any]]:
        end_payload: Optional[dict[str, Any]] = None
        async with self._lock:
            st = await self._load()
            poll = st.get("poll")
            if not poll or not st["poll_active"]:
                return False, {"error": "No poll to finalize."}
            poll_id = str(poll.get("poll_id") or "")
            if expected_poll_id and poll_id != expected_poll_id:
                return False, {"error": "Poll already finalized or superseded."}

            self._cancel_timers()
            options = poll.get("options") or []
            if not options:
                st["poll_active"] = False
                st["poll"] = None
                await self._save(st)
                return False, {"error": "Poll had no options."}

            _recompute_option_votes(poll)
            platforms = poll.get("platforms") or {}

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
            tied = [o for o in options if int(o.get("votes", 0)) == top_votes]
            winner = random.choice(tied)
            st["current"] = winner["name"]
            st["poll_active"] = False
            st["poll"] = None
            wkey = str(winner.get("username_key") or "").strip().lower()
            if wkey and wkey not in {str(w).lower() for w in st["winners"]}:
                st["winners"].append(wkey)

            winner_pv = winner.get("platform_votes") if isinstance(winner.get("platform_votes"), dict) else {}
            tw_votes = int(winner_pv.get("twitch", 0) or 0)
            yt_votes = int(winner_pv.get("youtube", 0) or 0)
            result_summary: dict[str, Any] = {
                "poll_id": poll_id,
                "winner": winner["name"],
                "username": winner["username"],
                "votes": top_votes,
                "platform_votes": {"twitch": tw_votes, "youtube": yt_votes},
                "options": [
                    {
                        "name": o.get("name"),
                        "username": o.get("username"),
                        "votes": int(o.get("votes", 0) or 0),
                        "platform_votes": dict(o.get("platform_votes") or {}),
                    }
                    for o in options
                ],
                "platforms": platforms,
                "reason": reason,
                "finalized_ts": int(time.time()),
                "game_applied": False,
                "game_error": None,
                "announced": False,
                "announcement": "",
            }
            st["last_result"] = result_summary
            await self._save(st)

        # External side effects outside lock
        if end_payload is not None and self._on_poll_end is not None:
            try:
                await self._on_poll_end(end_payload)
            except Exception:
                logger.exception("Failed sending poll_end for %s", result_summary["poll_id"])

        game_applied = False
        game_error: Optional[str] = None
        if self._on_set_hero_name is not None:
            try:
                game_res = await self._on_set_hero_name(result_summary["winner"])
                game_applied = bool(isinstance(game_res, dict) and game_res.get("success"))
                if not game_applied:
                    game_error = str(
                        (game_res or {}).get("error") if isinstance(game_res, dict) else "set_hero_name failed"
                    )
            except Exception as exc:
                game_error = str(exc)
                logger.exception("Failed dispatching set_hero_name for %s", result_summary["winner"])

        announcement = self._format_winner_announcement(result_summary)
        announced = False
        if self._on_announce is not None and announcement:
            try:
                await self._on_announce(announcement)
                announced = True
            except Exception:
                logger.exception("Failed announcing hero name winner %s", result_summary["winner"])

        if self._on_companion_event is not None:
            try:
                votes_txt = (
                    f"{result_summary['votes']} vote" + ("s" if result_summary["votes"] != 1 else "")
                    if result_summary["votes"] > 0
                    else "tiebreaker"
                )
                await self._on_companion_event(
                    "tip_toast",
                    {
                        "title": f"Hero Named: {result_summary['winner']}",
                        "subtitle": f"By {result_summary['username']} ({votes_txt})",
                        "ttl_sec": 6.0,
                    },
                )
            except Exception:
                logger.exception("Failed emitting companion tip_toast for hero name winner")

        result_summary["game_applied"] = game_applied
        result_summary["game_error"] = game_error
        result_summary["announced"] = announced
        result_summary["announcement"] = announcement

        async with self._lock:
            st2 = await self._load()
            st2["last_result"] = result_summary
            await self._save(st2)

        await self.db.append_audit(
            category="hero_name",
            source=reason,
            event_type="hero_name_poll_finalized",
            username=result_summary["username"],
            summary=f"Hero named '{result_summary['winner']}' ({result_summary['votes']} votes, game_applied={game_applied})",
            payload=result_summary,
        )
        return True, result_summary

    async def apply_hero_name_to_game(self, name: Optional[str] = None) -> tuple[bool, dict[str, Any]]:
        """Dispatch `set_hero_name` to Game WS for an explicit name or the current winning hero name."""
        st = await self._load()
        target = (name if name is not None else st.get("current") or "").strip()
        if not target:
            return False, {"error": "No hero name set to apply."}
        if name is not None:
            ok, cleaned = self.validate_name(target, st["blocklist"])
            if not ok:
                return False, {"error": f"Invalid hero name ({cleaned})."}
            target = cleaned
            st["current"] = target
            await self._save(st)
        if self._on_set_hero_name is None:
            return False, {"error": "Game bridge unavailable."}
        res = await self._on_set_hero_name(target)
        ok_game = bool(isinstance(res, dict) and res.get("success"))
        return ok_game, {"name": target, "game_applied": ok_game, "result": res}

    @staticmethod
    def _format_winner_announcement(result: dict[str, Any]) -> str:
        winner = result["winner"]
        submitter = result["username"]
        votes = int(result.get("votes", 0) or 0)
        pv = result.get("platform_votes") or {}
        tw = int(pv.get("twitch", 0) or 0)
        yt = int(pv.get("youtube", 0) or 0)
        if votes <= 0:
            return f'Hero Name Poll Winner: "{winner}" (suggested by {submitter})!'
        vote_word = "vote" if votes == 1 else "votes"
        if tw > 0 and yt > 0:
            return (
                f'Hero Name Poll Winner: "{winner}" (suggested by {submitter}) '
                f"with {votes} {vote_word} (Twitch: {tw}, YouTube: {yt})!"
            )
        return f'Hero Name Poll Winner: "{winner}" (suggested by {submitter}) with {votes} {vote_word}!'

    async def clear_session_winners(self) -> None:
        async with self._lock:
            self._cancel_timers()
            st = await self._load()
            st["winners"] = []
            st["poll_active"] = False
            st["poll"] = None
            await self._save(st)
