"""Outbound Casterlabs Caffeinated KOI WebSocket client (:8092) — STRICT TikTok-only event bridge."""
from __future__ import annotations

import asyncio
import json
import logging
import re
from typing import Any, Awaitable, Callable, Optional

import websockets

from hub.app.services.earnings import currency_to_usd_cents

logger = logging.getLogger("hub.casterlabs_ws")

_AUTH_REDACT_RE = re.compile(r"(authorization=)([^&\s\"']+)", re.IGNORECASE)
_VIEWER_PLATFORMS: tuple[str, ...] = ("TIKTOK", "TWITCH", "YOUTUBE")
_YT_VIDEO_ID_PATTERNS: tuple[re.Pattern[str], ...] = (
    re.compile(r"/vi(?:_webp)?/([A-Za-z0-9_-]{11})(?:/|\?|$)"),
    re.compile(r"[?&]v=([A-Za-z0-9_-]{11})(?:&|$)"),
    re.compile(r"/(?:live|shorts|embed)/([A-Za-z0-9_-]{11})(?:/|\?|$)"),
    re.compile(r"youtu\.be/([A-Za-z0-9_-]{11})(?:/|\?|$)"),
)


def _redact_secrets(text: str) -> str:
    return _AUTH_REDACT_RE.sub(r"\1[REDACTED]", str(text))


def extract_platform_viewer_count(
    data: dict[str, Any], platform: str
) -> tuple[Optional[int], Optional[bool]]:
    """Extract (viewer_count, is_live) for `platform` (e.g. 'TIKTOK') from a KOI_STATICS data dict."""
    if not isinstance(data, dict):
        return None, None

    plat_upper = str(platform or "").strip().upper()
    plat_lower = plat_upper.lower()
    if not plat_upper:
        return None, None

    is_live: Optional[bool] = None
    stream_states = data.get("streamStates") or data.get("stream_states") or {}
    if isinstance(stream_states, dict):
        st = stream_states.get(plat_upper)
        if st is None:
            st = stream_states.get(plat_lower)
        if isinstance(st, dict) and "is_live" in st:
            is_live = bool(st.get("is_live"))

    if is_live is False:
        return 0, False

    vc_map = data.get("viewerCounts") or data.get("viewer_counts") or {}
    if isinstance(vc_map, dict):
        raw_val = vc_map.get(plat_upper)
        if raw_val is None:
            raw_val = vc_map.get(plat_lower)
        if isinstance(raw_val, (int, float)) and not isinstance(raw_val, bool):
            return max(0, int(raw_val)), is_live
        if isinstance(raw_val, dict):
            for key in ("viewer_count", "viewers", "count", "value"):
                v = raw_val.get(key)
                if isinstance(v, (int, float)) and not isinstance(v, bool):
                    return max(0, int(v)), is_live
    return None, is_live


def extract_tiktok_viewer_count(data: dict[str, Any]) -> tuple[Optional[int], Optional[bool]]:
    """Extract (viewer_count, is_live) for TIKTOK from a KOI_STATICS data object."""
    return extract_platform_viewer_count(data, "TIKTOK")


def extract_koi_viewer_counts(
    data: dict[str, Any],
) -> dict[str, tuple[int, Optional[bool]]]:
    """Extract available (viewer_count, is_live) pairs for TIKTOK/TWITCH/YOUTUBE from KOI_STATICS."""
    out: dict[str, tuple[int, Optional[bool]]] = {}
    if not isinstance(data, dict):
        return out
    for plat in _VIEWER_PLATFORMS:
        count, is_live = extract_platform_viewer_count(data, plat)
        if count is not None:
            out[plat.lower()] = (count, is_live)
    return out


def _extract_yt_video_id_from_state(st: dict[str, Any]) -> Optional[str]:
    for key in ("thumbnail_url", "thumbnailUrl", "link", "url", "broadcast_id", "video_id"):
        raw = st.get(key)
        if not isinstance(raw, str) or not raw.strip():
            continue
        val = raw.strip()
        if key in ("broadcast_id", "video_id") and re.fullmatch(r"[A-Za-z0-9_-]{11}", val):
            return val
        for pat in _YT_VIDEO_ID_PATTERNS:
            m = pat.search(val)
            if m:
                return m.group(1)
    return None


def extract_youtube_live_video_id(data: dict[str, Any]) -> tuple[Optional[str], Optional[bool]]:
    """Extract (video_id, is_live) for YOUTUBE from a KOI_STATICS dict or STREAM_STATUS event."""
    if not isinstance(data, dict):
        return None, None
    st: Any = None
    stream_states = data.get("streamStates") or data.get("stream_states")
    if isinstance(stream_states, dict):
        st = stream_states.get("YOUTUBE")
        if st is None:
            st = stream_states.get("youtube")
    elif detect_koi_platform(data) == "YOUTUBE":
        st = data
    if not isinstance(st, dict):
        return None, None
    is_live: Optional[bool] = bool(st.get("is_live")) if "is_live" in st else None
    if is_live is False:
        return None, False
    return _extract_yt_video_id_from_state(st), is_live


def detect_koi_platform(event_data: dict[str, Any]) -> str:
    """Return uppercase platform identifier from a KOI event data dict (e.g. 'TIKTOK', 'TWITCH', 'YOUTUBE')."""
    if not isinstance(event_data, dict):
        return ""
    for container_key in ("streamer", "sender", "follower"):
        container = event_data.get(container_key)
        if isinstance(container, dict):
            p = str(container.get("platform") or "").strip().upper()
            if p:
                return p
    return str(event_data.get("platform") or "").strip().upper()


def extract_koi_message_text(event_data: dict[str, Any]) -> str:
    """Extract plain chat message text from KOI RICH_MESSAGE/CHAT `message`, `raw`, or `fragments[]`."""
    msg = event_data.get("message")
    if isinstance(msg, str) and msg.strip():
        return msg.strip()

    raw = event_data.get("raw")
    if isinstance(raw, str) and raw.strip():
        return raw.strip()

    fragments = event_data.get("fragments")
    if isinstance(fragments, list):
        parts = []
        for frag in fragments:
            if isinstance(frag, dict):
                t = frag.get("text") or frag.get("raw") or ""
                if t:
                    parts.append(str(t))
            elif isinstance(frag, str):
                parts.append(frag)
        joined = "".join(parts).strip()
        if joined:
            return joined

    return ""


class CasterlabsWSBridge:
    """Connects outbound to Casterlabs Caffeinated KOI WS (:8092).

    STRICT DEDUPLICATION RULE (WIRE_CONTRACT.md §3.3):
      - Consumes KOI_STATICS (and VIEWER_COUNT / STREAM_STATUS) viewer counts.
      - Consumes KOI RICH_MESSAGE (and legacy CHAT / DONATION) and FOLLOW events
        STRICTLY filtered to platform == "TIKTOK".
      - NEVER processes Twitch or YouTube chat/donations/follows from KOI
        (those come exclusively via /ws/streamerbot).
    """

    def __init__(
        self,
        ws_url: str = "",
        *,
        tiktok_cents_per_coin: float = 0.5,
        reconnect_sec: float = 3.0,
        on_connection_change: Optional[Callable[[bool], Awaitable[None]]] = None,
        on_tiktok_viewers: Optional[Callable[[int, Optional[bool]], Awaitable[None]]] = None,
        on_koi_viewers: Optional[Callable[[str, int, Optional[bool]], Awaitable[None]]] = None,
        on_youtube_stream_hint: Optional[Callable[[Optional[str], Optional[bool]], Awaitable[None]]] = None,
        on_chat_message: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_donation_event: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_community_event: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_inspector_event: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self.ws_url = ws_url.strip()
        self.tiktok_cents_per_coin = max(0.0, float(tiktok_cents_per_coin))
        self.reconnect_sec = max(1.0, float(reconnect_sec))
        self._on_connection_change = on_connection_change
        self._on_tiktok_viewers = on_tiktok_viewers
        self._on_koi_viewers = on_koi_viewers
        self._on_youtube_stream_hint = on_youtube_stream_hint
        self._on_chat_message = on_chat_message
        self._on_donation_event = on_donation_event
        self._on_community_event = on_community_event
        self._on_inspector_event = on_inspector_event

        self.connected: bool = False
        self._ws: Any = None
        self._task: Optional[asyncio.Task[None]] = None
        self._stop_event = asyncio.Event()

    def start(self) -> None:
        if not self.ws_url:
            logger.info("Casterlabs WS URL not configured in secrets.env; bridge idle.")
            return
        if self._task is None or self._task.done():
            self._stop_event.clear()
            self._task = asyncio.create_task(self._run_loop(), name="casterlabs_ws_bridge")

    async def stop(self) -> None:
        self._stop_event.set()
        if self._ws is not None:
            try:
                await self._ws.close()
            except Exception:
                pass
        if self._task is not None:
            self._task.cancel()
            try:
                await self._task
            except asyncio.CancelledError:
                pass
            self._task = None
        await self._set_connected(False)

    async def _set_connected(self, value: bool) -> None:
        if self.connected == value:
            return
        self.connected = value
        if self._on_connection_change is not None:
            await self._on_connection_change(value)

    async def _emit_viewer_count(
        self, platform: str, count: int, is_live: Optional[bool]
    ) -> None:
        plat = str(platform or "").strip().lower()
        if plat == "tiktok":
            if self._on_tiktok_viewers is not None:
                await self._on_tiktok_viewers(count, is_live)
            elif self._on_koi_viewers is not None:
                await self._on_koi_viewers("tiktok", count, is_live)
            return
        if plat in ("twitch", "youtube") and self._on_koi_viewers is not None:
            await self._on_koi_viewers(plat, count, is_live)

    async def _apply_koi_statics(self, data: dict[str, Any]) -> None:
        if self._on_youtube_stream_hint is not None:
            yt_vid, yt_live = extract_youtube_live_video_id(data)
            if yt_vid is not None or yt_live is not None:
                await self._on_youtube_stream_hint(yt_vid, yt_live)
        counts = extract_koi_viewer_counts(data)
        for plat, (count, is_live) in counts.items():
            await self._emit_viewer_count(plat, count, is_live)

    async def _run_loop(self) -> None:
        while not self._stop_event.is_set():
            was_connected = False
            try:
                async with websockets.connect(self.ws_url, ping_interval=None) as ws:
                    self._ws = ws
                    await self._set_connected(True)
                    was_connected = True
                    logger.info("Connected to Casterlabs KOI WS")
                    async for raw in ws:
                        if isinstance(raw, bytes):
                            raw = raw.decode("utf-8", errors="replace")
                        try:
                            packet = json.loads(raw)
                        except json.JSONDecodeError:
                            continue
                        if isinstance(packet, dict):
                            try:
                                reply = await self.handle_packet(packet)
                            except Exception as exc:
                                logger.warning(
                                    "Error handling Casterlabs packet (%s): %s",
                                    packet.get("type"),
                                    _redact_secrets(str(exc)),
                                )
                                continue
                            if reply is not None:
                                await ws.send(json.dumps(reply))
            except asyncio.CancelledError:
                break
            except Exception as exc:
                if was_connected:
                    logger.warning("Casterlabs KOI WS disconnected: %s", _redact_secrets(str(exc)))
                else:
                    logger.debug("Casterlabs KOI WS connect retry: %s", _redact_secrets(str(exc)))
            finally:
                self._ws = None
                await self._set_connected(False)

            try:
                await asyncio.wait_for(self._stop_event.wait(), timeout=self.reconnect_sec)
            except asyncio.TimeoutError:
                pass

    async def handle_packet(self, packet: dict[str, Any]) -> Optional[dict[str, Any]]:
        """Handle a single Casterlabs packet. Returns optional wire reply (READY/PONG)."""
        ptype = str(packet.get("type") or "").strip().upper()
        data = packet.get("data")
        if not isinstance(data, dict):
            data = {}

        if ptype == "INIT":
            koi_init = data.get("koi")
            if isinstance(koi_init, dict):
                await self._apply_koi_statics(koi_init)
            return {"type": "READY", "data": {}}
        if ptype == "PING":
            return {"type": "PONG", "data": {}}

        if self._on_inspector_event is not None:
            await self._on_inspector_event({"direction": "in", "channel": "casterlabs", "frame": packet})

        if ptype == "KOI_STATICS":
            await self._apply_koi_statics(data)
            return None

        if ptype == "KOI":
            event_payload = data
            if (
                not event_payload.get("event_type")
                and not event_payload.get("type")
                and isinstance(event_payload.get("event"), dict)
            ):
                event_payload = event_payload["event"]
            await self.handle_koi_event(event_payload)
            return None

        return None

    async def _handle_tiktok_chat(self, event_data: dict[str, Any]) -> dict[str, Any]:
        sender = event_data.get("sender") if isinstance(event_data.get("sender"), dict) else {}
        display_name = str(
            sender.get("displayname")
            or sender.get("display_name")
            or sender.get("username")
            or ""
        ).strip()
        username = str(sender.get("username") or display_name).strip()
        roles = [str(r).upper() for r in (sender.get("roles") or [])]
        attrs = {str(a).upper() for a in (event_data.get("attributes") or [])}
        text = extract_koi_message_text(event_data)
        if not text:
            return {"ok": True, "ignored": True, "reason": "empty_chat_message"}
        normalized = {
            "platform": "tiktok",
            "username": username,
            "display_name": display_name or username,
            "user_id": str(sender.get("id") or ""),
            "message": text,
            "is_first_words": "FIRST_TIME_CHATTER" in attrs,
            "is_mod": "MODERATOR" in roles,
            "is_broadcaster": "BROADCASTER" in roles,
            "is_subscriber": "SUBSCRIBER" in roles,
            "message_id": str(event_data.get("id") or event_data.get("meta_id") or ""),
        }
        if self._on_chat_message is not None:
            return await self._on_chat_message(normalized)
        return {"ok": True, "normalized": normalized}

    async def _handle_tiktok_donation(self, event_data: dict[str, Any]) -> dict[str, Any]:
        sender = event_data.get("sender") if isinstance(event_data.get("sender"), dict) else {}
        display_name = str(
            sender.get("displayname")
            or sender.get("display_name")
            or sender.get("username")
            or "Anonymous"
        ).strip()
        donations = event_data.get("donations") if isinstance(event_data.get("donations"), list) else []
        total_cents = 0
        total_count = 0
        gift_names: list[str] = []
        for d in donations:
            if not isinstance(d, dict):
                continue
            cnt = max(1, int(d.get("count", 1) or 1))
            total_count += cnt
            name = str(d.get("name") or "").strip()
            if name:
                gift_names.append(name)
            amt = float(d.get("amount", 0) or 0)
            currency = str(d.get("currency") or "TIKTOK_COINS").strip().upper()
            if currency in ("TIKTOK_COINS", "COINS", "COIN", ""):
                total_cents += int(round(amt * cnt * self.tiktok_cents_per_coin))
            else:
                total_cents += currency_to_usd_cents(amt * cnt, currency)

        if total_cents == 0 and event_data.get("amount_cents"):
            total_cents = max(0, int(event_data["amount_cents"]))

        normalized = {
            "platform": "tiktok",
            "kind": "tiktok_gift",
            "username": display_name,
            "amount_cents": total_cents,
            "count": max(1, total_count),
            "tier": "",
            "months": 0,
            "bits": 0,
            "gift_name": ", ".join(gift_names),
            "message": extract_koi_message_text(event_data),
            "event_id": str(event_data.get("id") or event_data.get("meta_id") or ""),
        }
        if self._on_donation_event is not None:
            return await self._on_donation_event(normalized)
        return {"ok": True, "normalized": normalized}

    async def handle_koi_event(self, event_data: dict[str, Any]) -> dict[str, Any]:
        """Process a KOI event data payload — viewer counts + STRICT TikTok-only chat/donations/follows."""
        platform = detect_koi_platform(event_data)
        ev_type = str(event_data.get("event_type") or event_data.get("type") or "").strip().upper()

        # Live viewer count / stream status updates (TikTok authoritative; Twitch/YouTube fallback-only)
        if ev_type == "VIEWER_COUNT" and platform in _VIEWER_PLATFORMS:
            raw_cnt = event_data.get("count")
            if isinstance(raw_cnt, (int, float)) and not isinstance(raw_cnt, bool):
                cnt = max(0, int(raw_cnt))
                await self._emit_viewer_count(platform.lower(), cnt, True)
                return {"ok": True, "event_type": "VIEWER_COUNT", "platform": platform.lower(), "count": cnt}
            return {"ok": True, "ignored": True, "reason": "missing_viewer_count"}

        if ev_type == "STREAM_STATUS" and platform in _VIEWER_PLATFORMS:
            if platform == "YOUTUBE" and self._on_youtube_stream_hint is not None:
                yt_vid, yt_live = extract_youtube_live_video_id(event_data)
                if yt_vid is not None or yt_live is not None:
                    await self._on_youtube_stream_hint(yt_vid, yt_live)
            if "is_live" in event_data and not bool(event_data.get("is_live")):
                await self._emit_viewer_count(platform.lower(), 0, False)
                return {"ok": True, "event_type": "STREAM_STATUS", "platform": platform.lower(), "is_live": False}
            return {"ok": True, "ignored": True, "reason": "stream_status_live"}

        if platform != "TIKTOK":
            return {"ok": True, "ignored": True, "reason": f"non_tiktok_platform:{platform or 'unknown'}"}

        # Casterlabs KOI v2 emits chat messages (and gifts with non-empty `donations[]`) as RICH_MESSAGE.
        # Legacy KOI emitted CHAT / DONATION separately; keep both supported.
        if ev_type == "RICH_MESSAGE":
            donations = event_data.get("donations")
            if isinstance(donations, list) and any(isinstance(d, dict) for d in donations):
                return await self._handle_tiktok_donation(event_data)
            return await self._handle_tiktok_chat(event_data)

        if ev_type == "CHAT":
            return await self._handle_tiktok_chat(event_data)

        if ev_type == "DONATION":
            return await self._handle_tiktok_donation(event_data)

        if ev_type == "FOLLOW":
            follower = event_data.get("follower") if isinstance(event_data.get("follower"), dict) else {}
            sender = event_data.get("sender") if isinstance(event_data.get("sender"), dict) else {}
            display_name = str(
                follower.get("displayname")
                or follower.get("display_name")
                or follower.get("username")
                or sender.get("displayname")
                or sender.get("display_name")
                or sender.get("username")
                or ""
            ).strip()
            normalized = {
                "platform": "tiktok",
                "kind": "tiktok_follow",
                "username": display_name,
                "reward_title": "",
                "reward_id": "",
                "input": "",
                "event_id": str(event_data.get("id") or ""),
            }
            if self._on_community_event is not None:
                return await self._on_community_event(normalized)
            return {"ok": True, "normalized": normalized}

        return {"ok": True, "ignored": True, "reason": f"unhandled_koi_type:{ev_type}"}
