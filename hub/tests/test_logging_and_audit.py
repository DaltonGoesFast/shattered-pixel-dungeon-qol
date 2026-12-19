"""Tests for Stream Hub logging configuration, bridge disconnect logging, and audit_log clarity."""
from __future__ import annotations

import asyncio
import json
import logging

import pytest

from hub.app.bridges.casterlabs_ws import CasterlabsWSBridge
from hub.app.bridges.game_ws import GameWSBridge
from hub.app.bridges.obs_ws import OBSWSBridge
from hub.app.logging_setup import _HANDLER_TAG, configure_hub_logging
from hub.app.runtime import HubRuntime


def test_configure_hub_logging_idempotent_and_formats(monkeypatch: pytest.MonkeyPatch, capsys):
    monkeypatch.delenv("SPD_HUB_WATCHDOG", raising=False)
    monkeypatch.delenv("SPD_HUB_LOG_LEVEL", raising=False)

    root = configure_hub_logging()
    root_again = configure_hub_logging()
    assert root is root_again
    assert root.level == logging.INFO
    assert root.propagate is False

    tagged = [h for h in root.handlers if getattr(h, _HANDLER_TAG, False)]
    assert len(tagged) == 1

    # Standalone format includes timestamp prefix
    child = logging.getLogger("hub.test_standalone")
    child.info("hello standalone")
    err_out = capsys.readouterr().err
    assert "INFO    [hub.test_standalone] hello standalone" in err_out
    # First token starts with YYYY-MM-DD HH:MM:SS
    line = [l for l in err_out.splitlines() if "hello standalone" in l][-1]
    assert line[:4].isdigit() and line[4] == "-"

    # Watchdog format omits duplicate timestamp
    monkeypatch.setenv("SPD_HUB_WATCHDOG", "1")
    configure_hub_logging()
    tagged_after = [h for h in root.handlers if getattr(h, _HANDLER_TAG, False)]
    assert len(tagged_after) == 1

    child.info("hello watchdog")
    wd_out = capsys.readouterr().err
    wd_line = [l for l in wd_out.splitlines() if "hello watchdog" in l][-1]
    assert wd_line.startswith("INFO    [hub.test_standalone] hello watchdog")


@pytest.mark.asyncio
async def test_summon_cooldown_audit_log_records_skipped_reason(hub_runtime: HubRuntime):
    res1 = await hub_runtime.economy.handle_chat_message(
        {"platform": "twitch", "username": "ViewerOne", "message": "!summon rat"}
    )
    assert res1["ok"] is True

    # Immediate repeat hits 60s cooldown and returns ok=True, skipped="cooldown"
    res2 = await hub_runtime.economy.handle_chat_message(
        {"platform": "twitch", "username": "ViewerOne", "message": "!summon rat"}
    )
    assert res2.get("skipped") == "cooldown"

    rows = await hub_runtime.db.list_audit(limit=10)
    cmd_rows = [r for r in rows if r["category"] == "command" and r["event_type"] == "!summon"]
    assert len(cmd_rows) >= 2
    latest = cmd_rows[0]
    assert "skipped: cooldown" in latest["summary"]
    assert latest["payload"].get("skipped") == "cooldown"


class _FakeConnectedWS:
    def __init__(self, frames: list[str] | None = None):
        self._frames = list(frames or [])

    async def __aenter__(self):
        return self

    async def __aexit__(self, exc_type, exc, tb):
        return False

    async def send(self, _data: str) -> None:
        return None

    async def recv(self) -> str:
        if not self._frames:
            raise RuntimeError("eof")
        return self._frames.pop(0)

    def __aiter__(self):
        return self

    async def __anext__(self) -> str:
        raise RuntimeError("socket dropped mid-stream")


class _FailingOfflineWS:
    async def __aenter__(self):
        raise ConnectionRefusedError("connection refused")

    async def __aexit__(self, exc_type, exc, tb):
        return False


@pytest.mark.asyncio
async def test_bridge_disconnect_logs_warning_when_connected_else_debug(
    hub_runtime: HubRuntime, monkeypatch: pytest.MonkeyPatch, caplog: pytest.LogCaptureFixture
):
    # 1. GameWSBridge: connected -> drops -> WARNING
    game_bridge = GameWSBridge(url="ws://127.0.0.1:5001", reconnect_sec=0.01)

    def _connect_game_drop(*_args, **_kwargs):
        game_bridge._stop_event.set()
        return _FakeConnectedWS()

    monkeypatch.setattr("hub.app.bridges.game_ws.websockets.connect", _connect_game_drop)
    with caplog.at_level(logging.DEBUG, logger="hub.game_ws"):
        await game_bridge._run_loop()
    assert any(
        r.levelno == logging.WARNING and "Game WS disconnected" in r.message
        for r in caplog.records
    )

    caplog.clear()

    # 2. GameWSBridge: offline connect retry -> DEBUG (not WARNING)
    game_offline = GameWSBridge(url="ws://127.0.0.1:5001", reconnect_sec=0.01)

    def _connect_game_offline(*_args, **_kwargs):
        game_offline._stop_event.set()
        return _FailingOfflineWS()

    monkeypatch.setattr("hub.app.bridges.game_ws.websockets.connect", _connect_game_offline)
    with caplog.at_level(logging.DEBUG, logger="hub.game_ws"):
        await game_offline._run_loop()
    assert not any(r.levelno >= logging.WARNING for r in caplog.records)
    assert any(
        r.levelno == logging.DEBUG and "Game WS connect retry" in r.message
        for r in caplog.records
    )

    caplog.clear()

    # 3. OBSWSBridge: connected after Hello+Identified -> drops -> WARNING
    obs_bridge = OBSWSBridge(hub_runtime.db, url="ws://127.0.0.1:4456", reconnect_sec=0.01)

    def _connect_obs_drop(*_args, **_kwargs):
        obs_bridge._stop_event.set()
        return _FakeConnectedWS([json.dumps({"op": 0, "d": {}}), json.dumps({"op": 2, "d": {}})])

    monkeypatch.setattr("hub.app.bridges.obs_ws.websockets.connect", _connect_obs_drop)
    with caplog.at_level(logging.DEBUG, logger="hub.obs_ws"):
        await obs_bridge._run_loop()
    assert any(
        r.levelno == logging.WARNING and "OBS WS disconnected" in r.message
        for r in caplog.records
    )

    caplog.clear()

    # 4. CasterlabsWSBridge: connected -> drops -> WARNING (secret redacted)
    cl_bridge = CasterlabsWSBridge(ws_url="wss://example.test?authorization=SECRET_TOKEN_XYZ", reconnect_sec=0.01)

    def _connect_cl_drop(*_args, **_kwargs):
        cl_bridge._stop_event.set()
        return _FakeConnectedWS()

    monkeypatch.setattr("hub.app.bridges.casterlabs_ws.websockets.connect", _connect_cl_drop)
    with caplog.at_level(logging.DEBUG, logger="hub.casterlabs_ws"):
        await cl_bridge._run_loop()
    assert any(
        r.levelno == logging.WARNING and "Casterlabs KOI WS disconnected" in r.message
        for r in caplog.records
    )
    assert all("SECRET_TOKEN_XYZ" not in r.message for r in caplog.records)
