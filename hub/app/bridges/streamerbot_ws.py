"""WebSocket server bridge for Streamer.bot (/ws/streamerbot) per WIRE_CONTRACT.md §2."""
from __future__ import annotations

import logging
from typing import Any, Awaitable, Callable, Optional

from fastapi import WebSocket

from hub.app.event_bus import current_capture, make_envelope

logger = logging.getLogger("hub.streamerbot_ws")


class StreamerbotWSBridge:
    """Manages thin two-way Streamer.bot WebSocket connections (/ws/streamerbot)."""

    def __init__(
        self,
        *,
        on_connection_change: Optional[Callable[[bool], Awaitable[None]]] = None,
        on_chat_message: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_donation_event: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_community_event: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_passive_earn_batch: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_stream_lifecycle: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_poll_status: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_poll_update: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_poll_result: Optional[Callable[[dict[str, Any]], Awaitable[Any]]] = None,
        on_inspector_event: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self._on_connection_change = on_connection_change
        self._on_chat_message = on_chat_message
        self._on_donation_event = on_donation_event
        self._on_community_event = on_community_event
        self._on_passive_earn_batch = on_passive_earn_batch
        self._on_stream_lifecycle = on_stream_lifecycle
        self._on_poll_status = on_poll_status
        self._on_poll_update = on_poll_update
        self._on_poll_result = on_poll_result
        self._on_inspector_event = on_inspector_event
        self._clients: list[WebSocket] = []
        self.client_info: dict[str, Any] = {}

    @property
    def connected(self) -> bool:
        return len(self._clients) > 0

    async def connect(self, ws: WebSocket) -> None:
        await ws.accept()
        was_connected = self.connected
        if ws in self._clients:
            self._clients.remove(ws)
        self._clients.append(ws)
        logger.info("Streamer.bot WS connected (clients=%d)", len(self._clients))
        if not was_connected and self._on_connection_change is not None:
            await self._on_connection_change(True)

    async def disconnect(self, ws: WebSocket) -> None:
        was_present = ws in self._clients
        if was_present:
            self._clients.remove(ws)
            logger.info("Streamer.bot WS disconnected (clients=%d)", len(self._clients))
        if not self.connected and self._on_connection_change is not None:
            await self._on_connection_change(False)

    async def _send_envelope(self, envelope: dict[str, Any]) -> None:
        cap = current_capture()
        if cap is not None:
            cap.streamerbot_messages.append(envelope)
        if self._on_inspector_event is not None:
            await self._on_inspector_event({"direction": "out", "channel": "streamerbot", "frame": envelope})
        # Deliver outbound frames to the newest active socket only so duplicate
        # Streamer.bot connections never cause double chat replies or TTS without
        # triggering a reconnect ping-pong loop by force-closing older sockets.
        dead: list[WebSocket] = []
        for ws in reversed(list(self._clients)):
            try:
                await ws.send_json(envelope)
                break
            except Exception as exc:
                logger.warning("Streamer.bot WS send_json(%s) failed: %s", envelope.get("type"), exc)
                dead.append(ws)
        for ws in dead:
            await self.disconnect(ws)

    async def send_chat_reply(
        self, platform: str, text: str, reply_to_id: Optional[str] = None
    ) -> None:
        plat = (platform or "twitch").strip().lower()
        if plat == "tiktok":
            # Never send TikTok chat replies over Streamer.bot
            return
        if plat not in ("twitch", "youtube", "both"):
            plat = "both"
        frame = make_envelope(
            "chat_reply",
            {
                "platform": plat,
                "text": str(text),
                "reply_to_id": reply_to_id,
            },
        )
        await self._send_envelope(frame)

    async def send_tts_speak(
        self,
        text: str,
        voice_alias: Optional[str] = None,
        priority: str = "normal",
    ) -> None:
        if not text:
            return
        prio = priority if priority in ("normal", "high") else "normal"
        frame = make_envelope(
            "tts_speak",
            {
                "text": str(text),
                "voice_alias": voice_alias,
                "priority": prio,
            },
        )
        await self._send_envelope(frame)

    async def send_poll_create(
        self,
        *,
        poll_id: str,
        title: str,
        options: list[str],
        duration_sec: int = 60,
        platforms: Optional[list[str]] = None,
        channel_points_per_vote: int = 0,
    ) -> None:
        clean_opts = [str(o).strip() for o in (options or []) if str(o).strip()]
        if len(clean_opts) < 2:
            return
        plats = [
            str(p).strip().lower()
            for p in (platforms or ["twitch", "youtube"])
            if str(p).strip().lower() in ("twitch", "youtube")
        ] or ["twitch", "youtube"]
        max_opts = 4 if "youtube" in plats else 5
        frame = make_envelope(
            "poll_create",
            {
                "poll_id": str(poll_id),
                "title": str(title or "Name the hero").strip() or "Name the hero",
                "options": clean_opts[:max_opts],
                "duration_sec": max(15, min(1800, int(duration_sec or 60))),
                "platforms": plats,
                "channel_points_per_vote": max(0, int(channel_points_per_vote or 0)),
            },
        )
        await self._send_envelope(frame)

    async def send_poll_end(
        self,
        *,
        poll_id: str,
        platforms: Optional[list[str]] = None,
        twitch_poll_id: str = "",
    ) -> None:
        plats = [
            str(p).strip().lower()
            for p in (platforms or ["youtube"])
            if str(p).strip().lower() in ("twitch", "youtube")
        ] or ["youtube"]
        payload: dict[str, Any] = {
            "poll_id": str(poll_id),
            "platforms": plats,
        }
        if twitch_poll_id:
            payload["twitch_poll_id"] = str(twitch_poll_id)
        frame = make_envelope("poll_end", payload)
        await self._send_envelope(frame)

    async def handle_inbound(
        self, frame: dict[str, Any], ws: Optional[WebSocket] = None
    ) -> dict[str, Any]:
        """Process one inbound Streamer.bot v2 envelope."""
        if not isinstance(frame, dict) or "type" not in frame:
            logger.warning("Streamer.bot WS received invalid envelope (missing 'type')")
            err = make_envelope(
                "error",
                {"code": "invalid_envelope", "message": "Missing 'type' field", "ref_type": ""},
            )
            if ws is not None:
                await ws.send_json(err)
            return {"ok": False, "error": "invalid_envelope"}

        msg_type = str(frame.get("type") or "").strip()
        payload = frame.get("payload")
        if not isinstance(payload, dict):
            payload = {}

        if self._on_inspector_event is not None:
            await self._on_inspector_event({"direction": "in", "channel": "streamerbot", "frame": frame})

        if msg_type == "ping":
            pong = make_envelope("pong", {"client_ts": payload.get("client_ts")})
            if ws is not None:
                await ws.send_json(pong)
            return {"ok": True, "type": "pong"}

        if msg_type == "hello":
            self.client_info = dict(payload)
            return {"ok": True, "type": "hello"}

        if msg_type == "chat_message":
            if self._on_chat_message is not None:
                return await self._on_chat_message(payload)
            return {"ok": True}

        if msg_type == "donation_event":
            if self._on_donation_event is not None:
                return await self._on_donation_event(payload)
            return {"ok": True}

        if msg_type == "community_event":
            if self._on_community_event is not None:
                return await self._on_community_event(payload)
            return {"ok": True}

        if msg_type == "passive_earn_batch":
            if self._on_passive_earn_batch is not None:
                return await self._on_passive_earn_batch(payload)
            return {"ok": True}

        if msg_type == "stream_lifecycle":
            if self._on_stream_lifecycle is not None:
                return await self._on_stream_lifecycle(payload)
            return {"ok": True}

        if msg_type == "poll_status":
            if self._on_poll_status is not None:
                return await self._on_poll_status(payload)
            return {"ok": True}

        if msg_type == "poll_update":
            if self._on_poll_update is not None:
                return await self._on_poll_update(payload)
            return {"ok": True}

        if msg_type == "poll_result":
            if self._on_poll_result is not None:
                return await self._on_poll_result(payload)
            return {"ok": True}

        logger.warning("Streamer.bot WS received unknown message type: %s", msg_type)
        err = make_envelope(
            "error",
            {
                "code": "unknown_type",
                "message": f"Unsupported streamerbot message type: {msg_type}",
                "ref_type": msg_type,
            },
        )
        if ws is not None:
            await ws.send_json(err)
        return {"ok": False, "error": "unknown_type"}
