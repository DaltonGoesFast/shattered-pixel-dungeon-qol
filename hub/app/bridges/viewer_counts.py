"""Viewer counts aggregator: Twitch Helix + YouTube Data API + TikTokLive."""
from __future__ import annotations

import asyncio
import logging
import re
import time
from typing import Any, Awaitable, Callable, Optional

import httpx

from hub.app.config import HubSettings

logger = logging.getLogger("hub.viewer_counts")

_SECRET_QUERY_RE = re.compile(
    r"((?:key|client_secret|authorization|access_token|token)=)([^&\s\"']+)",
    re.IGNORECASE,
)
_YT_WATCH_RENDERER_RE = re.compile(r'"videoViewCountRenderer"\s*:\s*\{(.{0,600})')
_YT_WATCH_ORIG_COUNT_RE = re.compile(r'"originalViewCount"\s*:\s*"(\d+)"')
_YT_WATCH_RUNS_COUNT_RE = re.compile(r'"viewCount"\s*:\s*\{"runs"\s*:\s*\[\{"text"\s*:\s*"([\d,]+)"')
_YT_WATCH_IS_LIVE_RE = re.compile(r'"isLive"\s*:\s*(true|false)')


def _sanitize_error(exc: Exception) -> str:
    """Return a concise, secret-free error description for logs and WS payloads."""
    if isinstance(exc, httpx.HTTPStatusError):
        status = exc.response.status_code
        detail = ""
        try:
            body = exc.response.json()
            if isinstance(body, dict):
                err_obj = body.get("error")
                if isinstance(err_obj, dict):
                    errors_list = err_obj.get("errors")
                    reason = (
                        errors_list[0].get("reason")
                        if isinstance(errors_list, list) and errors_list and isinstance(errors_list[0], dict)
                        else ""
                    )
                    msg = str(err_obj.get("message") or "").strip()
                    detail = f"{reason}: {msg}" if (reason and msg) else (reason or msg)
                elif isinstance(err_obj, str):
                    msg = str(body.get("message") or "").strip()
                    detail = f"{err_obj}: {msg}" if msg else err_obj
                elif body.get("message"):
                    detail = str(body["message"]).strip()
        except Exception:
            pass
        text = f"HTTP {status} ({detail})" if detail else f"HTTP {status}"
        return _SECRET_QUERY_RE.sub(r"\1[REDACTED]", text)
    return _SECRET_QUERY_RE.sub(r"\1[REDACTED]", f"{type(exc).__name__}: {exc}")


def _normalize_twitch_channel(raw: str) -> str:
    s = (raw or "").strip()
    if "twitch.tv/" in s.lower():
        s = s.rsplit("/", 1)[-1]
    return s.lstrip("@").strip().lower()


class ViewerCountsService:
    """Polls Twitch & YouTube live viewer counts and merges TikTokLive counts."""

    def __init__(
        self,
        settings: HubSettings,
        *,
        on_counts_update: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self.settings = settings
        self._on_counts_update = on_counts_update
        self._twitch_count: int = -1
        self._youtube_count: int = -1
        self._tiktok_count: int = -1
        self._stale: dict[str, bool] = {"twitch": False, "youtube": False, "tiktok": False}
        self._errors: dict[str, str] = {}
        self._last_logged_errors: dict[str, str] = {}
        self._missing_config_logged: set[str] = set()
        self._twitch_token: str = ""
        self._twitch_token_exp: float = 0.0
        self._youtube_video_ids: list[str] = []
        self._youtube_last_search_ts: float = 0.0
        self._youtube_watch_active: bool = False
        self._task: Optional[asyncio.Task[None]] = None
        self._stop_event = asyncio.Event()

    def _missing_twitch_keys(self) -> list[str]:
        missing: list[str] = []
        if not self.settings.twitch_client_id:
            missing.append("TWITCH_CLIENT_ID")
        if not self.settings.twitch_client_secret:
            missing.append("TWITCH_CLIENT_SECRET")
        if not _normalize_twitch_channel(self.settings.twitch_channel):
            missing.append("TWITCH_CHANNEL")
        return missing

    def _missing_youtube_keys(self) -> list[str]:
        missing: list[str] = []
        if not self.settings.youtube_api_key:
            missing.append("YOUTUBE_API_KEY")
        if not self.settings.youtube_channel_id:
            missing.append("YOUTUBE_CHANNEL_ID")
        return missing

    def _twitch_direct_configured(self) -> bool:
        return not self._missing_twitch_keys()

    def _youtube_direct_configured(self) -> bool:
        return not self._missing_youtube_keys()

    def get_payload(self) -> dict[str, Any]:
        """Return WIRE_CONTRACT §1.1 `viewer_counts` payload."""
        return {
            "twitch": self._twitch_count,
            "youtube": self._youtube_count,
            "tiktok": self._tiktok_count,
            "stale": dict(self._stale),
            "errors": dict(self._errors),
        }

    def start(self) -> None:
        if self._task is None or self._task.done():
            self._stop_event.clear()
            self._task = asyncio.create_task(self._poll_loop(), name="viewer_counts_poller")

    async def stop(self) -> None:
        self._stop_event.set()
        if self._task is not None:
            self._task.cancel()
            try:
                await self._task
            except asyncio.CancelledError:
                pass
            self._task = None

    async def update_tiktok(self, count: int, is_live: Optional[bool] = None) -> None:
        new_val = 0 if is_live is False else max(0, int(count))
        changed = (self._tiktok_count != new_val) or self._stale.get("tiktok", False)
        self._tiktok_count = new_val
        self._stale["tiktok"] = False
        self._errors.pop("tiktok", None)
        if changed and self._on_counts_update is not None:
            await self._on_counts_update(self.get_payload())

    async def _poll_loop(self) -> None:
        interval = max(10.0, float(self.settings.viewer_poll_interval_sec))
        while not self._stop_event.is_set():
            await self.poll_once()
            try:
                await asyncio.wait_for(self._stop_event.wait(), timeout=interval)
            except asyncio.TimeoutError:
                pass

    def _record_missing_config(self, platform: str, missing_keys: list[str]) -> None:
        msg = f"Missing {', '.join(missing_keys)} in secrets.env"
        if platform not in self._missing_config_logged:
            self._missing_config_logged.add(platform)
            logger.warning(
                "%s direct viewer count polling disabled: %s",
                platform.capitalize(),
                msg,
            )
        cur_count = self._twitch_count if platform == "twitch" else self._youtube_count
        # Only surface the missing-config note if no count has been populated yet
        if cur_count < 0:
            self._errors[platform] = msg

    def _record_poll_error(self, platform: str, exc: Exception) -> None:
        err_msg = _sanitize_error(exc)
        self._stale[platform] = True
        self._errors[platform] = err_msg
        if self._last_logged_errors.get(platform) != err_msg:
            self._last_logged_errors[platform] = err_msg
            logger.warning("%s viewer poll failed: %s", platform.capitalize(), err_msg)

    async def poll_once(self) -> dict[str, Any]:
        """Run one poll cycle against Twitch Helix & YouTube Data API (if configured)."""
        before = self.get_payload()
        missing_tw = self._missing_twitch_keys()
        missing_yt = self._missing_youtube_keys()

        if missing_tw:
            self._record_missing_config("twitch", missing_tw)
        if missing_yt:
            self._record_missing_config("youtube", missing_yt)

        if not missing_tw or not missing_yt:
            async with httpx.AsyncClient(timeout=8.0) as client:
                if not missing_tw:
                    await self._poll_twitch(client)
                if not missing_yt:
                    await self._poll_youtube(client)

        after = self.get_payload()
        if after != before and self._on_counts_update is not None:
            await self._on_counts_update(after)
        return after

    async def _get_twitch_app_token(self, client: httpx.AsyncClient, *, force_refresh: bool = False) -> str:
        now = time.time()
        if not force_refresh and self._twitch_token and now < (self._twitch_token_exp - 60):
            return self._twitch_token
        resp = await client.post(
            "https://id.twitch.tv/oauth2/token",
            data={
                "client_id": self.settings.twitch_client_id,
                "client_secret": self.settings.twitch_client_secret,
                "grant_type": "client_credentials",
            },
        )
        resp.raise_for_status()
        body = resp.json()
        self._twitch_token = str(body.get("access_token") or "")
        if not self._twitch_token:
            raise RuntimeError("Twitch OAuth response missing access_token")
        self._twitch_token_exp = now + float(body.get("expires_in", 3600) or 3600)
        return self._twitch_token

    async def _poll_twitch(self, client: httpx.AsyncClient) -> None:
        channel = _normalize_twitch_channel(self.settings.twitch_channel)
        try:
            token = await self._get_twitch_app_token(client)
            resp = await client.get(
                "https://api.twitch.tv/helix/streams",
                params={"user_login": channel},
                headers={
                    "Client-Id": self.settings.twitch_client_id,
                    "Authorization": f"Bearer {token}",
                },
            )
            if resp.status_code == 401:
                # App token expired or revoked — invalidate cache and retry once immediately.
                self._twitch_token = ""
                self._twitch_token_exp = 0.0
                token = await self._get_twitch_app_token(client, force_refresh=True)
                resp = await client.get(
                    "https://api.twitch.tv/helix/streams",
                    params={"user_login": channel},
                    headers={
                        "Client-Id": self.settings.twitch_client_id,
                        "Authorization": f"Bearer {token}",
                    },
                )
            resp.raise_for_status()
            data = resp.json().get("data") or []
            if data:
                self._twitch_count = max(0, int(data[0].get("viewer_count", 0) or 0))
            else:
                self._twitch_count = 0
            self._stale["twitch"] = False
            self._errors.pop("twitch", None)
            self._last_logged_errors.pop("twitch", None)
        except Exception as exc:
            self._record_poll_error("twitch", exc)

    async def _refresh_youtube_live_ids(self, client: httpx.AsyncClient, now: float) -> None:
        """Discover active live video IDs via search.list (100 quota units; throttled)."""
        search_resp = await client.get(
            "https://www.googleapis.com/youtube/v3/search",
            params={
                "part": "id",
                "channelId": self.settings.youtube_channel_id,
                "eventType": "live",
                "type": "video",
                "maxResults": 5,
                "key": self.settings.youtube_api_key,
            },
        )
        if search_resp.status_code == 403:
            # Quota exceeded or forbidden — back off for search_interval instead of hammering every tick.
            self._youtube_last_search_ts = now
        search_resp.raise_for_status()
        self._youtube_last_search_ts = now
        items = search_resp.json().get("items") or []
        ids: list[str] = []
        for item in items:
            if not isinstance(item, dict):
                continue
            vid = str((item.get("id") or {}).get("videoId") or "").strip()
            if vid and vid not in ids:
                ids.append(vid)
        self._youtube_video_ids = ids

    async def _poll_youtube(self, client: httpx.AsyncClient) -> None:
        search_interval = max(60.0, float(getattr(self.settings, "youtube_search_interval_sec", 300.0)))
        now = time.time()
        try:
            effective_search_interval = search_interval * 2.0 if self._youtube_video_ids else search_interval
            need_search = (
                self._youtube_last_search_ts == 0.0
                or (now - self._youtube_last_search_ts) >= effective_search_interval
            )
            if need_search:
                await self._refresh_youtube_live_ids(client, now)

            if not self._youtube_video_ids:
                self._youtube_count = 0
                self._stale["youtube"] = False
                self._errors.pop("youtube", None)
                self._last_logged_errors.pop("youtube", None)
                return

            vid_resp = await client.get(
                "https://www.googleapis.com/youtube/v3/videos",
                params={
                    "part": "liveStreamingDetails",
                    "id": ",".join(self._youtube_video_ids),
                    "key": self.settings.youtube_api_key,
                },
            )
            vid_resp.raise_for_status()
            vitems = vid_resp.json().get("items") or []
            total = 0
            still_live_ids: list[str] = []
            for item in vitems:
                if not isinstance(item, dict):
                    continue
                vid = str(item.get("id") or "").strip()
                details = item.get("liveStreamingDetails") or {}
                if not isinstance(details, dict):
                    continue
                if details.get("actualEndTime"):
                    # Stream has ended — drop from cache so next search discovers fresh stream
                    continue
                if vid:
                    still_live_ids.append(vid)
                raw_ccu = details.get("concurrentViewers")
                if raw_ccu is not None:
                    try:
                        total += max(0, int(raw_ccu))
                    except (TypeError, ValueError):
                        pass

            self._youtube_video_ids = still_live_ids
            self._youtube_count = total
            self._stale["youtube"] = False
            self._errors.pop("youtube", None)
            self._last_logged_errors.pop("youtube", None)
        except Exception as exc:
            self._record_poll_error("youtube", exc)

    async def _poll_youtube_watch_page(self, client: httpx.AsyncClient, video_id: str) -> None:
        """Fallback to scrape live concurrent viewer count from a YouTube watch page."""
        try:
            resp = await client.get(
                f"https://www.youtube.com/watch?v={video_id}",
                headers={
                    "Accept-Language": "en-US,en;q=0.9",
                    "User-Agent": "Mozilla/5.0",
                },
                follow_redirects=True,
            )
            resp.raise_for_status()
            m = _YT_WATCH_RENDERER_RE.search(resp.text)
            if not m:
                return
            snippet = m.group(1)
            live_m = _YT_WATCH_IS_LIVE_RE.search(snippet)
            if live_m and live_m.group(1) == "false":
                self._youtube_watch_active = False
                return
            cnt_m = _YT_WATCH_ORIG_COUNT_RE.search(snippet)
            if cnt_m:
                count = max(0, int(cnt_m.group(1)))
            else:
                runs_m = _YT_WATCH_RUNS_COUNT_RE.search(snippet)
                if not runs_m:
                    return
                count = max(0, int(runs_m.group(1).replace(",", "")))
            self._youtube_count = count
            self._youtube_watch_active = True
            self._stale["youtube"] = False
            self._errors.pop("youtube", None)
            self._last_logged_errors.pop("youtube", None)
        except Exception as exc:
            err_msg = _sanitize_error(exc)
            if self._last_logged_errors.get("youtube_watch") != err_msg:
                self._last_logged_errors["youtube_watch"] = err_msg
                logger.warning("YouTube watch-page viewer fallback failed: %s", err_msg)
