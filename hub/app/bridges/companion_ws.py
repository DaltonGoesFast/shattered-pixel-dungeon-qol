"""WebSocket server bridge for Godot Companion (/ws/companion) per WIRE_CONTRACT.md §1."""
from __future__ import annotations

import logging
from typing import Any, Awaitable, Callable, Optional

from fastapi import WebSocket

from hub.app.event_bus import current_capture, make_envelope

logger = logging.getLogger("hub.companion_ws")


class CompanionWSBridge:
    """Single WebSocket hub for Godot Companion (Main + Vertical + CompanionAudio)."""

    def __init__(
        self,
        *,
        build_state_sync: Callable[[], Awaitable[dict[str, Any]]],
        on_settings_update: Callable[[dict[str, Any]], Awaitable[dict[str, Any]]],
        on_profile_select: Callable[[dict[str, Any]], Awaitable[Optional[dict[str, Any]]]],
        on_profile_save: Callable[[dict[str, Any]], Awaitable[dict[str, Any]]],
        on_profile_delete: Callable[[dict[str, Any]], Awaitable[bool]],
        on_earnings_action: Callable[[dict[str, Any]], Awaitable[dict[str, Any]]],
        on_inspector_event: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self._build_state_sync = build_state_sync
        self._on_settings_update = on_settings_update
        self._on_profile_select = on_profile_select
        self._on_profile_save = on_profile_save
        self._on_profile_delete = on_profile_delete
        self._on_earnings_action = on_earnings_action
        self._on_inspector_event = on_inspector_event
        self._clients: set[WebSocket] = set()

    @property
    def client_count(self) -> int:
        return len(self._clients)

    async def connect(self, ws: WebSocket) -> None:
        await ws.accept()
        # Immediately hydrate client with atomic state_sync BEFORE registering in
        # self._clients so concurrent broadcasts (e.g. connection_status) can never
        # arrive ahead of the initial state_sync frame.
        sync_payload = await self._build_state_sync()
        frame = make_envelope("state_sync", sync_payload)
        await ws.send_json(frame)
        self._clients.add(ws)
        logger.info("Companion WS connected (clients=%d)", len(self._clients))
        if self._on_inspector_event is not None:
            await self._on_inspector_event({"direction": "out", "channel": "companion", "frame": frame})

    async def disconnect(self, ws: WebSocket) -> None:
        was_present = ws in self._clients
        self._clients.discard(ws)
        if was_present:
            logger.info("Companion WS disconnected (clients=%d)", len(self._clients))

    async def broadcast(self, msg_type: str, payload: dict[str, Any]) -> dict[str, Any]:
        """Broadcast a typed v2 envelope to all connected Companion clients (and record if simulating)."""
        frame = make_envelope(msg_type, payload)
        cap = current_capture()
        if cap is not None:
            cap.companion_messages.append(frame)
        if self._on_inspector_event is not None:
            await self._on_inspector_event({"direction": "out", "channel": "companion", "frame": frame})

        dead: list[WebSocket] = []
        for ws in list(self._clients):
            try:
                await ws.send_json(frame)
            except Exception as exc:
                logger.warning("Companion WS send_json(%s) failed: %s", msg_type, exc)
                dead.append(ws)
        for ws in dead:
            self._clients.discard(ws)
        return frame

    async def _send_error(
        self, ws: Optional[WebSocket], code: str, message: str, ref_type: str
    ) -> dict[str, Any]:
        frame = make_envelope(
            "error",
            {"code": code, "message": message, "ref_type": ref_type},
        )
        if ws is not None:
            await ws.send_json(frame)
        return frame

    async def handle_inbound(
        self, frame: dict[str, Any], ws: Optional[WebSocket] = None
    ) -> dict[str, Any]:
        """Process one inbound Godot -> Hub v2 envelope."""
        if not isinstance(frame, dict) or "type" not in frame:
            logger.warning("Companion WS received invalid envelope (missing 'type')")
            await self._send_error(ws, "invalid_envelope", "Missing required 'type' field", "")
            return {"ok": False, "error": "invalid_envelope"}

        msg_type = str(frame.get("type") or "").strip()
        payload = frame.get("payload")
        if not isinstance(payload, dict):
            payload = {}

        if self._on_inspector_event is not None:
            await self._on_inspector_event({"direction": "in", "channel": "companion", "frame": frame})

        if msg_type == "ping":
            pong = make_envelope("pong", {"client_ts": payload.get("client_ts")})
            if ws is not None:
                await ws.send_json(pong)
            return {"ok": True, "type": "pong"}

        try:
            if msg_type == "settings_update":
                if not isinstance(payload.get("settings"), dict):
                    await self._send_error(ws, "invalid_payload", "Missing required object 'settings'", msg_type)
                    return {"ok": False, "error": "invalid_payload"}
                res = await self._on_settings_update(payload)
                return {"ok": True, "type": msg_type, "data": res}

            if msg_type == "profile_select":
                pname = str(payload.get("profile_name") or "").strip()
                if not pname:
                    await self._send_error(ws, "invalid_payload", "Missing required field 'profile_name'", msg_type)
                    return {"ok": False, "error": "invalid_payload"}
                res = await self._on_profile_select(payload)
                if res is None:
                    await self._send_error(ws, "not_found", f"Profile '{pname}' not found", msg_type)
                    return {"ok": False, "error": "not_found"}
                return {"ok": True, "type": msg_type, "data": res}

            if msg_type == "profile_save":
                pname = str(payload.get("profile_name") or "").strip()
                if not pname:
                    await self._send_error(ws, "invalid_payload", "Missing required field 'profile_name'", msg_type)
                    return {"ok": False, "error": "invalid_payload"}
                res = await self._on_profile_save(payload)
                return {"ok": True, "type": msg_type, "data": res}

            if msg_type == "profile_delete":
                pname = str(payload.get("profile_name") or "").strip()
                if not pname:
                    await self._send_error(ws, "invalid_payload", "Missing required field 'profile_name'", msg_type)
                    return {"ok": False, "error": "invalid_payload"}
                deleted = await self._on_profile_delete(payload)
                if not deleted:
                    await self._send_error(ws, "delete_failed", f"Cannot delete profile '{pname}'", msg_type)
                    return {"ok": False, "error": "delete_failed"}
                return {"ok": True, "type": msg_type}

            if msg_type == "earnings_action":
                res = await self._on_earnings_action(payload)
                return {"ok": True, "type": msg_type, "data": res}

            logger.warning("Companion WS received unknown message type: %s", msg_type)
            await self._send_error(ws, "unknown_type", f"Unknown message type: {msg_type}", msg_type)
            return {"ok": False, "error": "unknown_type"}
        except (ValueError, TypeError, KeyError) as exc:
            logger.warning("Companion WS invalid payload for %s: %s", msg_type, exc)
            await self._send_error(ws, "invalid_payload", str(exc), msg_type)
            return {"ok": False, "error": str(exc)}
