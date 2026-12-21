"""Native TikTokLive bridge — replaces Casterlabs KOI for TikTok chat, gifts, follows, and viewers."""
from __future__ import annotations

import asyncio
import logging
from typing import Any, Awaitable, Callable, Optional

logger = logging.getLogger("hub.tiktok_live")

try:
    from TikTokLive import TikTokLiveClient
    from TikTokLive.client.web.web_settings import WebDefaults
    from TikTokLive.events import (
        CommentEvent,
        ConnectEvent,
        DisconnectEvent,
        FollowEvent,
        GiftEvent,
        LiveEndEvent,
        RoomUserSeqEvent,
    )

    _TIKTOK_LIVE_AVAILABLE = True
except ImportError:  # pragma: no cover - optional runtime dependency
    TikTokLiveClient = None  # type: ignore[assignment,misc]
    WebDefaults = None  # type: ignore[assignment,misc]
    CommentEvent = None  # type: ignore[assignment,misc]
    ConnectEvent = None  # type: ignore[assignment,misc]
    DisconnectEvent = None  # type: ignore[assignment,misc]
    FollowEvent = None  # type: ignore[assignment,misc]
    GiftEvent = None  # type: ignore[assignment,misc]
    LiveEndEvent = None  # type: ignore[assignment,misc]
    RoomUserSeqEvent = None  # type: ignore[assignment,misc]
    _TIKTOK_LIVE_AVAILABLE = False


def _normalize_username(raw: str) -> str:
    return str(raw or "").strip().lstrip("@").strip()


def _get_attr(obj: Any, *names: str, default: Any = None) -> Any:
    if obj is None:
        return default
    if isinstance(obj, dict):
        for name in names:
            val = obj.get(name)
            if val is not None:
                return val
        return default
    for name in names:
        val = getattr(obj, name, None)
        if val is not None:
            return val
    return default


def _extract_image_url(img: Any) -> str:
    if img is None:
        return ""
    if isinstance(img, str):
        return img.strip()
    direct = _get_attr(img, "url", "src")
    if isinstance(direct, str) and direct.strip():
        return direct.strip()
    for list_attr in ("m_urls", "url_list", "urls"):
        urls = _get_attr(img, list_attr)
        if isinstance(urls, (list, tuple)):
            for u in urls:
                if isinstance(u, str) and u.strip():
                    return u.strip()
    return ""


def _extract_emotes(event: Any) -> list[dict[str, Any]]:
    """Extract normalized TikTok comment emotes from a CommentEvent or dict."""
    raw_emotes = _get_attr(event, "emotes", "emote_list")
    if not raw_emotes or not isinstance(raw_emotes, (list, tuple)):
        return []
    out: list[dict[str, Any]] = []
    for entry in raw_emotes:
        emote_obj = _get_attr(entry, "emote") or entry
        name = str(
            _get_attr(emote_obj, "name", "emote_id", "id", "text", default="") or ""
        ).strip()
        url = _extract_image_url(_get_attr(emote_obj, "image", "img") or emote_obj)
        if not name and not url:
            continue
        item: dict[str, Any] = {"name": name, "url": url}
        idx = _get_attr(entry, "index")
        if isinstance(idx, int) and not isinstance(idx, bool):
            item["index"] = idx
        start = _get_attr(entry, "start")
        end = _get_attr(entry, "end")
        if isinstance(start, int) and not isinstance(start, bool):
            item["start"] = start
        if isinstance(end, int) and not isinstance(end, bool):
            item["end"] = end
        out.append(item)
    return out


def _extract_badges(event: Any, user: Any) -> tuple[list[dict[str, str]], set[str]]:
    """Extract normalized badges and lowercased role/badge tokens."""
    raw_badges: list[Any] = []
    for src in (
        _get_attr(event, "user_badges", "badges"),
        _get_attr(user, "badges", "user_badges"),
    ):
        if isinstance(src, (list, tuple)):
            raw_badges.extend(src)

    badges: list[dict[str, str]] = []
    tokens: set[str] = set()
    for b in raw_badges:
        if isinstance(b, str):
            label = b.strip()
            if label:
                badges.append({"name": label, "url": ""})
                tokens.add(label.lower())
            continue
        label = str(
            _get_attr(b, "name", "title", "type", "badge_type", "text", default="") or ""
        ).strip()
        if not label:
            text_obj = _get_attr(b, "text", "display_text")
            if text_obj is not None:
                label = str(_get_attr(text_obj, "default_pattern", "key", default="") or "").strip()
        url = _extract_image_url(_get_attr(b, "image", "icon", "img") or b)
        scene = str(_get_attr(b, "badge_scene", "scene", default="") or "").strip()
        if scene:
            tokens.add(scene.lower())
        if label:
            tokens.add(label.lower())
        if label or url:
            badges.append({"name": label, "url": url})
    return badges, tokens


def _extract_event_id(event: Any) -> str:
    common = _get_attr(event, "common")
    for candidate in (
        _get_attr(common, "msg_id", "message_id", "id"),
        _get_attr(event, "msg_id", "message_id", "event_id", "id"),
    ):
        if candidate is None:
            continue
        s = str(candidate).strip()
        if s and s != "0":
            return s
    return ""


def _extract_user_fields(user: Any) -> tuple[str, str, str, str]:
    username = str(
        _get_attr(user, "unique_id", "username", "nickname", default="") or ""
    ).strip()
    display_name = str(
        _get_attr(user, "nickname", "display_name", "unique_id", "username", default="") or username
    ).strip()
    user_id = str(_get_attr(user, "id", "user_id", default="") or "").strip()
    user_color = str(_get_attr(user, "color", "user_color", default="") or "").strip()
    return username, display_name or username, user_id, user_color


def _extract_is_subscriber(event: Any, user: Any, role_tokens: set[str]) -> bool:
    if bool(_get_attr(event, "is_subscriber", "is_subscribed", default=False)):
        return True
    if bool(_get_attr(user, "is_subscriber", "is_subscribed", default=False)):
        return True
    user_attr = _get_attr(user, "user_attr")
    if bool(_get_attr(user_attr, "is_subscribe", "is_subscriber", default=False)):
        return True
    sub_info = _get_attr(user, "subscribe_info")
    if isinstance(sub_info, bool):
        return sub_info
    if sub_info is not None:
        flag = _get_attr(sub_info, "is_subscription", "is_subscribed", "is_sub")
        if flag is not None:
            return bool(flag)
    return any(t in role_tokens for t in ("subscriber", "sub", "badge_scene_type_sub_badge"))


def _extract_is_mod(event: Any, user: Any, role_tokens: set[str]) -> bool:
    if bool(_get_attr(event, "is_mod", "is_moderator", default=False)):
        return True
    if bool(_get_attr(user, "is_mod", "is_moderator", default=False)):
        return True
    user_attr = _get_attr(user, "user_attr")
    if bool(_get_attr(user_attr, "is_admin", "is_moderator", default=False)):
        return True
    return any(t in role_tokens for t in ("mod", "moderator", "admin"))


def _extract_is_broadcaster(
    event: Any, user: Any, username: str, channel_username: str, role_tokens: set[str]
) -> bool:
    if bool(_get_attr(event, "is_broadcaster", default=False)):
        return True
    if bool(_get_attr(user, "is_broadcaster", default=False)):
        return True
    if channel_username and username and username.lower() == channel_username.lower():
        return True
    return any(t in role_tokens for t in ("broadcaster", "host", "owner", "anchor"))


def _extract_viewer_count(event: Any) -> Optional[int]:
    for key in ("m_total", "viewer_count", "total", "count"):
        val = _get_attr(event, key)
        if isinstance(val, (int, float)) and not isinstance(val, bool):
            return max(0, int(val))
    return None


class TikTokLiveBridge:
    """Connects directly to a TikTok LIVE room using TikTokLive (no Casterlabs required)."""

    def __init__(
        self,
        username: str = "",
        *,
        eulerstream_api_key: str = "",
        tiktok_cents_per_coin: float = 0.5,
        poll_interval_sec: float = 30.0,
        on_connection_change: Optional[Callable[[bool], Awaitable[None]]] = None,
        on_tiktok_viewers: Optional[Callable[[int, Optional[bool]], Awaitable[None]]] = None,
        on_chat_message: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_donation_event: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_community_event: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_inspector_event: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self.username = _normalize_username(username)
        self.eulerstream_api_key = str(eulerstream_api_key or "").strip()
        self.tiktok_cents_per_coin = max(0.0, float(tiktok_cents_per_coin))
        self.poll_interval_sec = max(1.0, float(poll_interval_sec))
        self._on_connection_change = on_connection_change
        self._on_tiktok_viewers = on_tiktok_viewers
        self._on_chat_message = on_chat_message
        self._on_donation_event = on_donation_event
        self._on_community_event = on_community_event
        self._on_inspector_event = on_inspector_event

        self.connected: bool = False
        self.auto_connect: bool = True
        self._status: str = "unconfigured" if not self.username else "disconnected"
        self._last_error: str = ""
        self._last_logged_error: str = ""
        self._manual_disconnect: bool = False
        self._missing_lib_logged: bool = False

        self._client: Any = None
        self._poll_task: Optional[asyncio.Task[None]] = None
        self._client_task: Optional[asyncio.Task[None]] = None
        self._stop_event = asyncio.Event()
        self._wake_event = asyncio.Event()

    # ------------------------------------------------------------------
    # Helpers
    # ------------------------------------------------------------------

    def _redact(self, text: str) -> str:
        s = str(text)
        if self.eulerstream_api_key:
            s = s.replace(self.eulerstream_api_key, "[REDACTED]")
        return s

    def _set_error(self, msg: str, *, log_level: int = logging.WARNING) -> None:
        clean = self._redact(msg)
        self._last_error = clean
        if clean and clean != self._last_logged_error:
            self._last_logged_error = clean
            logger.log(log_level, "TikTokLive: %s", clean)

    def _clear_error(self) -> None:
        self._last_error = ""
        self._last_logged_error = ""

    async def _set_connected(self, value: bool) -> None:
        if self.connected == value:
            return
        self.connected = value
        if self._on_connection_change is not None:
            await self._on_connection_change(value)

    async def _emit_inspector(self, event_name: str, payload: dict[str, Any]) -> None:
        if self._on_inspector_event is not None:
            await self._on_inspector_event(
                {
                    "direction": "in",
                    "channel": "tiktok",
                    "frame": {"event": event_name, "data": payload},
                }
            )

    def _build_client(self) -> Any:
        if not _TIKTOK_LIVE_AVAILABLE or TikTokLiveClient is None:
            raise RuntimeError("TikTokLive package is not installed")
        if self.eulerstream_api_key and WebDefaults is not None:
            WebDefaults.tiktok_sign_api_key = self.eulerstream_api_key
        client = TikTokLiveClient(unique_id=self.username)
        client.add_listener(ConnectEvent, self._handle_connect_event)
        client.add_listener(DisconnectEvent, self._handle_disconnect_event)
        client.add_listener(CommentEvent, self.handle_comment_event)
        client.add_listener(GiftEvent, self.handle_gift_event)
        client.add_listener(FollowEvent, self.handle_follow_event)
        client.add_listener(RoomUserSeqEvent, self.handle_room_user_seq_event)
        client.add_listener(LiveEndEvent, self.handle_live_end_event)
        return client

    def _current_status(self) -> str:
        if not self.username:
            return "unconfigured"
        if self.connected:
            return "connected"
        return self._status

    # ------------------------------------------------------------------
    # Public control API
    # ------------------------------------------------------------------

    def get_status(self) -> dict[str, Any]:
        return {
            "connected": self.connected,
            "status": self._current_status(),
            "username": self.username,
            "auto_connect": self.auto_connect,
            "has_euler_key": bool(self.eulerstream_api_key),
            "last_error": self._last_error,
        }

    def set_auto_connect(self, enabled: bool) -> None:
        self.auto_connect = bool(enabled)
        if not self.username:
            self._status = "unconfigured"
            return
        if self.auto_connect:
            self._manual_disconnect = False
            if not self.connected and self._status != "connecting":
                self._status = "waiting"
            self._wake_event.set()
        else:
            if not self.connected and self._status == "waiting":
                self._status = "disconnected"

    def start(self) -> None:
        if not self.username:
            self._status = "unconfigured"
            logger.info("TIKTOK_USERNAME not configured in secrets.env; TikTokLive bridge idle.")
            return
        if not _TIKTOK_LIVE_AVAILABLE:
            self._status = "disconnected"
            if not self._missing_lib_logged:
                self._missing_lib_logged = True
                self._set_error("TikTokLive package is not installed")
            return
        if self._poll_task is None or self._poll_task.done():
            self._stop_event.clear()
            self._status = "waiting" if (self.auto_connect and not self._manual_disconnect) else "disconnected"
            self._poll_task = asyncio.create_task(self._poll_loop(), name="tiktok_live_poller")

    async def stop(self) -> None:
        self._stop_event.set()
        self._wake_event.set()
        await self._teardown_client()
        if self._poll_task is not None:
            self._poll_task.cancel()
            try:
                await self._poll_task
            except asyncio.CancelledError:
                pass
            self._poll_task = None
        await self._set_connected(False)
        self._status = "unconfigured" if not self.username else "disconnected"

    async def connect_now(self) -> dict[str, Any]:
        if not self.username:
            self._status = "unconfigured"
            return {"ok": False, "error": "TIKTOK_USERNAME is not configured", **self.get_status()}
        if not _TIKTOK_LIVE_AVAILABLE:
            self._set_error("TikTokLive package is not installed")
            return {"ok": False, "error": self._last_error, **self.get_status()}
        if self.connected:
            return {"ok": True, "already_connected": True, **self.get_status()}
        if self._client_task is not None and not self._client_task.done():
            return {"ok": True, "connecting": True, **self.get_status()}

        self._manual_disconnect = False
        self._status = "connecting"
        try:
            client = self._client or self._build_client()
            self._client = client
            is_live = await client.is_live()
        except Exception as exc:
            self._set_error(f"Live check failed: {type(exc).__name__}: {exc}")
            self._status = "waiting" if self.auto_connect else "disconnected"
            return {"ok": False, "error": self._last_error, **self.get_status()}

        if not is_live:
            self._clear_error()
            self._status = "waiting" if self.auto_connect else "disconnected"
            return {"ok": False, "error": "Channel is not currently live", **self.get_status()}

        self._clear_error()
        self._launch_client_task(client)
        return {"ok": True, **self.get_status()}

    async def disconnect_now(self) -> dict[str, Any]:
        self._manual_disconnect = True
        await self._teardown_client()
        await self._set_connected(False)
        self._status = "unconfigured" if not self.username else "disconnected"
        return {"ok": True, **self.get_status()}

    # ------------------------------------------------------------------
    # Polling & client lifecycle
    # ------------------------------------------------------------------

    def _launch_client_task(self, client: Any) -> None:
        if self._client_task is not None and not self._client_task.done():
            return
        self._status = "connecting"
        self._client_task = asyncio.create_task(
            self._run_client(client), name="tiktok_live_client"
        )

    async def _run_client(self, client: Any) -> None:
        try:
            start_fn = getattr(client, "connect", None) or getattr(client, "start", None)
            if start_fn is not None:
                await start_fn()
        except asyncio.CancelledError:
            raise
        except Exception as exc:
            self._set_error(f"Connection failed: {type(exc).__name__}: {exc}")
        finally:
            if self._client is client:
                self._client = None
            await self._set_connected(False)
            if not self._stop_event.is_set():
                if not self.username:
                    self._status = "unconfigured"
                elif self.auto_connect and not self._manual_disconnect:
                    self._status = "waiting"
                else:
                    self._status = "disconnected"
                self._wake_event.set()

    async def _teardown_client(self) -> None:
        client = self._client
        self._client = None
        if client is not None:
            disc_fn = getattr(client, "disconnect", None)
            if disc_fn is not None:
                try:
                    await disc_fn()
                except Exception:
                    pass
        if self._client_task is not None:
            self._client_task.cancel()
            try:
                await self._client_task
            except asyncio.CancelledError:
                pass
            self._client_task = None

    async def _poll_loop(self) -> None:
        while not self._stop_event.is_set():
            self._wake_event.clear()
            should_poll = (
                bool(self.username)
                and _TIKTOK_LIVE_AVAILABLE
                and self.auto_connect
                and not self._manual_disconnect
                and not self.connected
                and (self._client_task is None or self._client_task.done())
            )
            if should_poll:
                self._status = "waiting"
                try:
                    client = self._build_client()
                    is_live = await client.is_live()
                    if is_live and not self._stop_event.is_set() and self.auto_connect and not self._manual_disconnect:
                        self._clear_error()
                        self._client = client
                        self._launch_client_task(client)
                        logger.info("TikTokLive detected @%s is live; connecting.", self.username)
                    else:
                        self._clear_error()
                except asyncio.CancelledError:
                    break
                except Exception as exc:
                    self._set_error(
                        f"Status poll failed: {type(exc).__name__}: {exc}",
                        log_level=logging.DEBUG,
                    )

            stop_wait = asyncio.create_task(self._stop_event.wait())
            wake_wait = asyncio.create_task(self._wake_event.wait())
            try:
                await asyncio.wait(
                    {stop_wait, wake_wait},
                    timeout=self.poll_interval_sec,
                    return_when=asyncio.FIRST_COMPLETED,
                )
            finally:
                for task in (stop_wait, wake_wait):
                    if not task.done():
                        task.cancel()

    # ------------------------------------------------------------------
    # TikTokLive event handlers
    # ------------------------------------------------------------------

    async def _handle_connect_event(self, _event: Any) -> None:
        self._clear_error()
        self._status = "connected"
        await self._set_connected(True)
        logger.info("Connected to TikTok LIVE for @%s", self.username)
        await self._emit_inspector("connect", {"username": self.username})

    async def _handle_disconnect_event(self, _event: Any) -> None:
        was_connected = self.connected
        await self._set_connected(False)
        if not self.username:
            self._status = "unconfigured"
        elif self.auto_connect and not self._manual_disconnect:
            self._status = "waiting"
        else:
            self._status = "disconnected"
        if was_connected:
            logger.info("Disconnected from TikTok LIVE for @%s", self.username)
        await self._emit_inspector("disconnect", {"username": self.username})
        self._wake_event.set()

    async def handle_comment_event(self, event: Any) -> dict[str, Any]:
        text = str(_get_attr(event, "comment", "message", default="") or "").strip()
        if not text:
            return {"ok": True, "ignored": True, "reason": "empty_chat_message"}

        user = _get_attr(event, "user")
        username, display_name, user_id, user_color = _extract_user_fields(user)
        if not username:
            return {"ok": True, "ignored": True, "reason": "missing_username"}

        badges, role_tokens = _extract_badges(event, user)
        normalized = {
            "platform": "tiktok",
            "username": username,
            "display_name": display_name,
            "user_id": user_id,
            "message": text,
            "is_first_words": bool(_get_attr(event, "is_first_words", default=False)),
            "is_mod": _extract_is_mod(event, user, role_tokens),
            "is_broadcaster": _extract_is_broadcaster(
                event, user, username, self.username, role_tokens
            ),
            "is_subscriber": _extract_is_subscriber(event, user, role_tokens),
            "message_id": _extract_event_id(event),
            "user_color": user_color,
            "emotes": _extract_emotes(event),
            "badges": badges,
        }
        await self._emit_inspector("comment", normalized)
        if self._on_chat_message is not None:
            return await self._on_chat_message(normalized)
        return {"ok": True, "normalized": normalized}

    async def handle_gift_event(self, event: Any) -> dict[str, Any]:
        gift = _get_attr(event, "gift")
        if bool(_get_attr(gift, "streakable", default=False)) and bool(
            _get_attr(event, "streaking", default=False)
        ):
            return {"ok": True, "ignored": True, "reason": "gift_streaking"}

        user = _get_attr(event, "user")
        username, display_name, _user_id, _user_color = _extract_user_fields(user)
        diamond_count = int(
            _get_attr(gift, "diamond_count", default=0)
            or _get_attr(event, "diamond_count", default=0)
            or 0
        )
        repeat_count = max(
            1,
            int(_get_attr(event, "repeat_count", "count", default=1) or 1),
        )
        amount_cents = int(round(diamond_count * repeat_count * self.tiktok_cents_per_coin))
        gift_name = str(
            _get_attr(gift, "name", default="") or _get_attr(event, "gift_name", default="") or ""
        ).strip()
        message = str(_get_attr(event, "comment", "message", default="") or "").strip()

        normalized = {
            "platform": "tiktok",
            "kind": "tiktok_gift",
            "username": display_name or username or "Anonymous",
            "amount_cents": amount_cents,
            "count": repeat_count,
            "tier": "",
            "months": 0,
            "bits": 0,
            "gift_name": gift_name,
            "message": message,
            "event_id": _extract_event_id(event),
        }
        await self._emit_inspector("gift", normalized)
        if self._on_donation_event is not None:
            return await self._on_donation_event(normalized)
        return {"ok": True, "normalized": normalized}

    async def handle_follow_event(self, event: Any) -> dict[str, Any]:
        user = _get_attr(event, "user")
        username, display_name, _user_id, _user_color = _extract_user_fields(user)
        normalized = {
            "platform": "tiktok",
            "kind": "tiktok_follow",
            "username": display_name or username,
            "reward_title": "",
            "reward_id": "",
            "input": "",
            "event_id": _extract_event_id(event),
        }
        await self._emit_inspector("follow", normalized)
        if self._on_community_event is not None:
            return await self._on_community_event(normalized)
        return {"ok": True, "normalized": normalized}

    async def handle_room_user_seq_event(self, event: Any) -> dict[str, Any]:
        count = _extract_viewer_count(event)
        if count is None:
            return {"ok": True, "ignored": True, "reason": "missing_viewer_count"}
        await self._emit_inspector("viewers", {"count": count, "is_live": True})
        if self._on_tiktok_viewers is not None:
            await self._on_tiktok_viewers(count, True)
        return {"ok": True, "event_type": "viewers", "count": count, "is_live": True}

    async def handle_live_end_event(self, _event: Any = None) -> dict[str, Any]:
        await self._emit_inspector("live_end", {"username": self.username, "is_live": False})
        if self._on_tiktok_viewers is not None:
            await self._on_tiktok_viewers(0, False)
        await self._set_connected(False)
        if not self.username:
            self._status = "unconfigured"
        elif self.auto_connect and not self._manual_disconnect:
            self._status = "waiting"
        else:
            self._status = "disconnected"
        self._wake_event.set()
        return {"ok": True, "event_type": "live_end", "is_live": False}

    # ------------------------------------------------------------------
    # Offline simulator entrypoint
    # ------------------------------------------------------------------

    async def handle_simulated_event(
        self, event_type: str, payload: dict[str, Any]
    ) -> dict[str, Any]:
        ev_type = str(event_type or "").strip().lower()
        data = payload if isinstance(payload, dict) else {}

        if ev_type == "chat":
            username = str(data.get("username") or data.get("display_name") or "tiktok_viewer").strip()
            display_name = str(data.get("display_name") or username).strip()
            text = str(data.get("message") or data.get("comment") or "").strip()
            if not text:
                return {"ok": True, "ignored": True, "reason": "empty_chat_message"}
            normalized = {
                "platform": "tiktok",
                "username": username,
                "display_name": display_name,
                "user_id": str(data.get("user_id") or ""),
                "message": text,
                "is_first_words": bool(data.get("is_first_words", False)),
                "is_mod": bool(data.get("is_mod", False)),
                "is_broadcaster": bool(data.get("is_broadcaster", False)),
                "is_subscriber": bool(data.get("is_subscriber", False)),
                "message_id": str(data.get("message_id") or data.get("id") or ""),
                "user_color": str(data.get("user_color") or ""),
                "emotes": list(data.get("emotes") or []) if isinstance(data.get("emotes"), list) else [],
                "badges": list(data.get("badges") or []) if isinstance(data.get("badges"), list) else [],
            }
            await self._emit_inspector("comment", normalized)
            if self._on_chat_message is not None:
                return await self._on_chat_message(normalized)
            return {"ok": True, "normalized": normalized}

        if ev_type in ("gift", "donation"):
            username = str(data.get("display_name") or data.get("username") or "Anonymous").strip()
            count = max(1, int(data.get("count", data.get("repeat_count", 1)) or 1))
            if data.get("amount_cents") is not None:
                amount_cents = max(0, int(data["amount_cents"]))
            else:
                coins = float(
                    data.get("diamond_count")
                    if data.get("diamond_count") is not None
                    else data.get("coins", data.get("amount", 0)) or 0
                )
                amount_cents = int(round(coins * count * self.tiktok_cents_per_coin))
            normalized = {
                "platform": "tiktok",
                "kind": str(data.get("kind") or "tiktok_gift"),
                "username": username,
                "amount_cents": amount_cents,
                "count": count,
                "tier": str(data.get("tier") or ""),
                "months": int(data.get("months", 0) or 0),
                "bits": int(data.get("bits", 0) or 0),
                "gift_name": str(data.get("gift_name") or data.get("name") or ""),
                "message": str(data.get("message") or ""),
                "event_id": str(data.get("event_id") or data.get("id") or ""),
                "is_test": bool(data.get("is_test", True)),
            }
            await self._emit_inspector("gift", normalized)
            if self._on_donation_event is not None:
                return await self._on_donation_event(normalized)
            return {"ok": True, "normalized": normalized}

        if ev_type == "follow":
            username = str(data.get("display_name") or data.get("username") or "tiktok_follower").strip()
            normalized = {
                "platform": "tiktok",
                "kind": "tiktok_follow",
                "username": username,
                "reward_title": "",
                "reward_id": "",
                "input": "",
                "event_id": str(data.get("event_id") or data.get("id") or ""),
            }
            await self._emit_inspector("follow", normalized)
            if self._on_community_event is not None:
                return await self._on_community_event(normalized)
            return {"ok": True, "normalized": normalized}

        if ev_type == "viewers":
            raw_cnt = data.get("count", data.get("viewer_count", 0))
            count = max(0, int(raw_cnt or 0))
            is_live_raw = data.get("is_live")
            is_live: Optional[bool] = True if is_live_raw is None else bool(is_live_raw)
            await self._emit_inspector("viewers", {"count": count, "is_live": is_live})
            if self._on_tiktok_viewers is not None:
                await self._on_tiktok_viewers(count, is_live)
            return {"ok": True, "event_type": "viewers", "count": count, "is_live": is_live}

        if ev_type == "live_end":
            return await self.handle_live_end_event(data)

        return {"ok": False, "error": f"Unsupported simulated TikTok event_type: {ev_type}"}
