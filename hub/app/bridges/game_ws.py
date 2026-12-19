"""Outbound WebSocket client to Java Game Mod (:5001) with request_id Future tracking."""
from __future__ import annotations

import asyncio
import json
import logging
import uuid
from typing import Any, Awaitable, Callable, Optional

import websockets

from hub.app.event_bus import current_capture

logger = logging.getLogger("hub.game_ws")


class GameWSBridge:
    """Sole 2.0 client to the SPD Java Game Mod WebSocket (:5001)."""

    def __init__(
        self,
        url: str = "ws://127.0.0.1:5001",
        *,
        command_timeout_sec: float = 5.0,
        reconnect_sec: float = 2.0,
        on_connection_change: Optional[Callable[[bool], Awaitable[None]]] = None,
        on_snapshot: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_ui_state: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_ui_layout: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_game_event: Optional[Callable[[str, dict[str, Any]], Awaitable[None]]] = None,
    ):
        self.url = url
        self.command_timeout_sec = max(0.5, float(command_timeout_sec))
        self.reconnect_sec = max(0.5, float(reconnect_sec))
        self._on_connection_change = on_connection_change
        self._on_snapshot = on_snapshot
        self._on_ui_state = on_ui_state
        self._on_ui_layout = on_ui_layout
        self._on_game_event = on_game_event

        self.connected: bool = False
        self.snapshot: dict[str, Any] = {}
        self._ws: Any = None
        self._task: Optional[asyncio.Task[None]] = None
        self._stop_event = asyncio.Event()
        self._pending: dict[str, asyncio.Future[dict[str, Any]]] = {}

    def start(self) -> None:
        if self._task is None or self._task.done():
            self._stop_event.clear()
            self._task = asyncio.create_task(self._run_loop(), name="game_ws_bridge")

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
        if not value:
            for req_id, fut in list(self._pending.items()):
                if not fut.done():
                    fut.set_result({"request_id": req_id, "success": False, "error": "Game disconnected."})
            self._pending.clear()
        if self._on_connection_change is not None:
            await self._on_connection_change(value)

    async def _run_loop(self) -> None:
        while not self._stop_event.is_set():
            was_connected = False
            try:
                async with websockets.connect(self.url, ping_interval=20, ping_timeout=10) as ws:
                    self._ws = ws
                    await self._set_connected(True)
                    was_connected = True
                    logger.info("Connected to Game WS at %s", self.url)
                    async for raw in ws:
                        if isinstance(raw, bytes):
                            raw = raw.decode("utf-8", errors="replace")
                        try:
                            data = json.loads(raw)
                        except json.JSONDecodeError:
                            continue
                        if isinstance(data, dict):
                            await self.handle_inbound(data)
            except asyncio.CancelledError:
                break
            except Exception as exc:
                if was_connected:
                    logger.warning("Game WS disconnected (%s): %s", self.url, exc)
                else:
                    logger.debug("Game WS connect retry (%s): %s", self.url, exc)
            finally:
                self._ws = None
                await self._set_connected(False)

            try:
                await asyncio.wait_for(self._stop_event.wait(), timeout=self.reconnect_sec)
            except asyncio.TimeoutError:
                pass

    async def handle_inbound(self, data: dict[str, Any]) -> None:
        """Process a single flat-JSON message from Game Mod (:5001) or simulator."""
        msg_type = data.get("type")
        if not msg_type:
            # Full GameStateSnapshot (no top-level type)
            self.snapshot = data
            if self._on_snapshot is not None:
                await self._on_snapshot(data)
            return

        t = str(msg_type).strip()
        if t == "ui_state":
            if self._on_ui_state is not None:
                await self._on_ui_state(data)
            return
        if t == "ui_layout":
            if self._on_ui_layout is not None:
                await self._on_ui_layout(data)
            return
        if t in ("hero_died", "boss_slain"):
            if self._on_game_event is not None:
                await self._on_game_event(t, data)
            return
        if t.endswith("_result"):
            req_id = str(data.get("request_id") or "").strip()
            fut = self._pending.pop(req_id, None) if req_id else None
            if fut is None and self._pending:
                # Fallback for legacy Java responses lacking request_id: resolve oldest pending Future
                oldest_key = next(iter(self._pending))
                fut = self._pending.pop(oldest_key, None)
            if fut is not None and not fut.done():
                fut.set_result(data)

    async def send_command(
        self,
        command: str,
        params: Optional[dict[str, Any]] = None,
        *,
        timeout: Optional[float] = None,
    ) -> dict[str, Any]:
        """Send a flat-JSON command to Game WS and await its correlated *_result response."""
        payload = dict(params or {})
        req_id = str(payload.get("request_id") or f"req-{uuid.uuid4().hex[:8]}")
        payload["command"] = command
        payload["request_id"] = req_id

        cap = current_capture()
        if cap is not None:
            cap.game_commands.append(dict(payload))

        if not self.connected or self._ws is None:
            if cap is not None and cap.mock_game_result is not None:
                mock = dict(cap.mock_game_result)
                mock.setdefault("type", f"{command}_result")
                mock["request_id"] = req_id
                mock.setdefault("success", True)
                return mock
            return {
                "type": f"{command}_result",
                "request_id": req_id,
                "success": False,
                "error": "Game is not connected.",
            }

        loop = asyncio.get_running_loop()
        fut: asyncio.Future[dict[str, Any]] = loop.create_future()
        self._pending[req_id] = fut
        try:
            await self._ws.send(json.dumps(payload))
            res = await asyncio.wait_for(fut, timeout=timeout or self.command_timeout_sec)
            return res
        except asyncio.TimeoutError:
            self._pending.pop(req_id, None)
            return {
                "type": f"{command}_result",
                "request_id": req_id,
                "success": False,
                "error": "Game command timed out.",
            }
        except Exception as exc:
            self._pending.pop(req_id, None)
            return {
                "type": f"{command}_result",
                "request_id": req_id,
                "success": False,
                "error": f"Game WS error: {exc}",
            }
