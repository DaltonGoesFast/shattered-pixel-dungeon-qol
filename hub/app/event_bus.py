"""Envelope helpers and simulation/inspector dispatch recording for Stream Hub 2.0."""
from __future__ import annotations

import contextvars
import time
from dataclasses import dataclass, field
from typing import Any, Optional

PROTOCOL_VERSION = 2


def make_envelope(
    msg_type: str,
    payload: Optional[dict[str, Any]] = None,
    ts: Optional[int] = None,
) -> dict[str, Any]:
    """Create a canonical v2 Hub WebSocket envelope."""
    return {
        "v": PROTOCOL_VERSION,
        "type": str(msg_type),
        "ts": int(ts if ts is not None else time.time()),
        "payload": payload if isinstance(payload, dict) else {},
    }


@dataclass
class SimulationCapture:
    """Captures outbound messages & optional mock game result during /api/debug/simulate."""

    companion_messages: list[dict[str, Any]] = field(default_factory=list)
    streamerbot_messages: list[dict[str, Any]] = field(default_factory=list)
    game_commands: list[dict[str, Any]] = field(default_factory=list)
    mock_game_result: Optional[dict[str, Any]] = None


_active_capture: contextvars.ContextVar[Optional[SimulationCapture]] = contextvars.ContextVar(
    "hub_simulation_capture", default=None
)


def current_capture() -> Optional[SimulationCapture]:
    return _active_capture.get()


class capture_dispatches:
    """Async/sync context manager that captures outbound dispatches for the simulator."""

    def __init__(self, mock_game_result: Optional[dict[str, Any]] = None):
        self.capture = SimulationCapture(mock_game_result=mock_game_result)
        self._token: Optional[contextvars.Token[Optional[SimulationCapture]]] = None

    def __enter__(self) -> SimulationCapture:
        self._token = _active_capture.set(self.capture)
        return self.capture

    def __exit__(self, exc_type, exc, tb) -> None:
        if self._token is not None:
            _active_capture.reset(self._token)
            self._token = None
