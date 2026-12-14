"""Tests for Casterlabs TikTok-only dedup, OBS rules, /ws/companion, and /ws/streamerbot."""
from __future__ import annotations

import pytest
from fastapi.testclient import TestClient

from hub.app.bridges.obs_ws import (
    KNOWN_UI_SCENES,
    OBSWSBridge,
    compute_obs_auth,
    compute_obs_crop,
    compute_obs_ui_actions,
    normalize_ui_scene,
)
from hub.app.db import DEFAULT_OBS_UI_ACTIONS
from hub.app.event_bus import capture_dispatches
from hub.app.runtime import HubRuntime


@pytest.mark.asyncio
async def test_casterlabs_handshake_and_strict_tiktok_dedup(hub_runtime: HubRuntime):
    # Handshake & keepalive
    assert await hub_runtime.casterlabs_ws.handle_packet({"type": "INIT", "data": {}}) == {"type": "READY", "data": {}}
    assert await hub_runtime.casterlabs_ws.handle_packet({"type": "PING", "data": {}}) == {"type": "PONG", "data": {}}

    # KOI_STATICS updates TikTok viewer count and resets to 0 when offline
    await hub_runtime.casterlabs_ws.handle_packet(
        {
            "type": "KOI_STATICS",
            "data": {"viewerCounts": {"TIKTOK": 88}, "streamStates": {"TIKTOK": {"is_live": True}}},
        }
    )
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 88
    await hub_runtime.casterlabs_ws.handle_packet(
        {
            "type": "KOI_STATICS",
            "data": {"viewerCounts": {"TIKTOK": 88}, "streamStates": {"TIKTOK": {"is_live": False}}},
        }
    )
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 0

    # STRICT DEDUP: Twitch and YouTube KOI events MUST be dropped
    twitch_res = await hub_runtime.casterlabs_ws.handle_koi_event(
        {
            "event_type": "CHAT",
            "streamer": {"platform": "TWITCH"},
            "sender": {"username": "tw_user", "displayname": "TwUser"},
            "message": "!fard",
        }
    )
    assert twitch_res.get("ignored") is True
    yt_res = await hub_runtime.casterlabs_ws.handle_koi_event(
        {
            "event_type": "DONATION",
            "streamer": {"platform": "YOUTUBE"},
            "sender": {"displayname": "YtUser"},
            "donations": [{"amount": 5, "currency": "USD", "count": 1}],
        }
    )
    assert yt_res.get("ignored") is True
    assert (await hub_runtime.earnings.get_snapshot())["total_cents"] == 0

    # TikTok CHAT: runs economy, fires Companion SFX/alerts, SUPPRESSES chat_reply!
    with capture_dispatches() as cap:
        tt_chat = await hub_runtime.casterlabs_ws.handle_koi_event(
            {
                "event_type": "CHAT",
                "streamer": {"platform": "TIKTOK"},
                "sender": {"username": "tt_fan", "displayname": "TikTokFan"},
                "message": "!fard",
            }
        )
    assert tt_chat["ok"] is True
    assert any(m["type"] == "play_sfx" and m["payload"]["sound_id"] == "fard" for m in cap.companion_messages)
    assert not any(m["type"] == "chat_reply" for m in cap.streamerbot_messages)

    # TikTok DONATION: writes earnings + donor points + paid_notice + Speaker.bot TTS!
    with capture_dispatches() as cap_gift:
        tt_gift = await hub_runtime.casterlabs_ws.handle_koi_event(
            {
                "event_type": "DONATION",
                "streamer": {"platform": "TIKTOK"},
                "sender": {"displayname": "GiftQueen"},
                "donations": [{"name": "Lion", "amount": 200, "currency": "TIKTOK_COINS", "count": 1}],
                "message": "Let's go!",
                "id": "tt-gift-1",
            }
        )
    assert tt_gift["ok"] is True
    assert tt_gift["amount_cents"] == 100
    assert any(m["type"] == "paid_notice" and m["payload"]["platform"] == "tiktok" for m in cap_gift.companion_messages)
    assert any(m["type"] == "tts_speak" and "GiftQueen" in m["payload"]["text"] for m in cap_gift.streamerbot_messages)

    # TikTok FOLLOW -> welcome_toast
    with capture_dispatches() as cap_fol:
        await hub_runtime.casterlabs_ws.handle_koi_event(
            {
                "event_type": "FOLLOW",
                "streamer": {"platform": "TIKTOK"},
                "follower": {"displayname": "NewFollower"},
                "id": "tt-fol-1",
            }
        )
    assert any(m["type"] == "welcome_toast" and m["payload"]["kind"] == "tiktok_follow" for m in cap_fol.companion_messages)


def test_obs_auth_crop_and_ui_rules():
    auth = compute_obs_auth("supersecretpassword", "lM1G234", "chal999")
    assert isinstance(auth, str) and len(auth) == 44

    inv_cfg = {"crop_top_closed": 683, "crop_top_min": 380, "no_expand_max_height": 100}
    assert compute_obs_crop(None, inv_cfg) == (683, True)
    crop_open, mask_en = compute_obs_crop({"open": True, "top": 70, "height": 180}, inv_cfg)
    assert crop_open == 380 and mask_en is False

    ui_cfg = {
        "enabled": True,
        "actions": [
            {
                "enabled": True,
                "scene_name": "LIVE",
                "source_name": "TITLE",
                "when": {"scenes": ["title"], "windows": []},
                "then": {"visible": True},
            }
        ],
    }
    rows_match = compute_obs_ui_actions("title", [], ui_cfg)
    assert rows_match[0]["enabled"] is True
    rows_no = compute_obs_ui_actions("GameScene", [], ui_cfg)
    assert rows_no[0]["enabled"] is False


def test_obs_ui_actions_play_along_lobby_matching_and_defaults():
    assert "play_along_lobby" in KNOWN_UI_SCENES
    assert normalize_ui_scene("play_along_lobby") == "play_along_lobby"
    assert normalize_ui_scene("PLAY_ALONG_LOBBY") == "play_along_lobby"
    assert normalize_ui_scene("playalonglobby") == "play_along_lobby"
    assert normalize_ui_scene("PlayAlongLobbyScene") == "play_along_lobby"

    # Default OBS UI actions include play_along_lobby with main menu / rankings layout
    assert DEFAULT_OBS_UI_ACTIONS["enabled"] is False
    default_rows = {
        r["source_name"]: r
        for r in compute_obs_ui_actions("play_along_lobby", [], DEFAULT_OBS_UI_ACTIONS)
    }
    assert default_rows["INGAME - TITLE"]["matched"] is True
    assert default_rows["INGAME - TITLE"]["enabled"] is True
    for hud_src in ("INGAME - GAME", "INGAME - INV", "INGAME - LOG", "INGAME - CHAL", "INGAME - STATUS"):
        assert default_rows[hud_src]["matched"] is True
        assert default_rows[hud_src]["enabled"] is False
    assert default_rows["INGAME - ALCHEMY"]["matched"] is False
    assert default_rows["INGAME - ALCHEMY"]["enabled"] is False

    # Alias and case-insensitive matching against play_along_lobby rule
    alias_rows = {
        r["source_name"]: r
        for r in compute_obs_ui_actions("PlayAlongLobbyScene", [], DEFAULT_OBS_UI_ACTIONS)
    }
    assert alias_rows["INGAME - TITLE"]["matched"] is True
    assert alias_rows["INGAME - GAME"]["enabled"] is False

    # Gameplay scene reverses visibility cleanly
    game_rows = {
        r["source_name"]: r
        for r in compute_obs_ui_actions("game", [], DEFAULT_OBS_UI_ACTIONS)
    }
    assert game_rows["INGAME - TITLE"]["matched"] is False
    assert game_rows["INGAME - TITLE"]["enabled"] is False
    assert game_rows["INGAME - GAME"]["matched"] is False
    assert game_rows["INGAME - GAME"]["enabled"] is True


@pytest.mark.asyncio
async def test_obs_apply_ui_state_dispatches_play_along_lobby(hub_runtime: HubRuntime):
    cfg = {
        "enabled": True,
        "actions": [
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - TITLE",
                "scene_item_id": 11,
                "when": {"scenes": ["title", "rankings", "play_along_lobby"], "windows": []},
                "then": {"visible": True},
            },
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - GAME",
                "scene_item_id": 12,
                "when": {"scenes": ["title", "rankings", "play_along_lobby"], "windows": []},
                "then": {"visible": False},
            },
        ],
    }
    await hub_runtime.db.set_obs_rule("ui_actions", cfg)

    sent: list[tuple[str, dict]] = []
    bridge = OBSWSBridge(hub_runtime.db)
    bridge.connected = True

    async def fake_send(req_type: str, req_data: dict | None = None, timeout: float = 3.0) -> dict:
        sent.append((req_type, dict(req_data or {})))
        return {"ok": True}

    bridge.send_request = fake_send  # type: ignore[method-assign]

    await bridge.apply_ui_state({"scene": "play_along_lobby", "open_windows": []})
    assert sent == [
        (
            "SetSceneItemEnabled",
            {"sceneName": "V01 LIVE - MAIN", "sceneItemId": 11, "sceneItemEnabled": True},
        ),
        (
            "SetSceneItemEnabled",
            {"sceneName": "V01 LIVE - MAIN", "sceneItemId": 12, "sceneItemEnabled": False},
        ),
    ]


def test_companion_ws_lifecycle_and_bidirectional_sync(client: TestClient):
    with client.websocket_connect("/ws/companion") as ws:
        # Immediately receives state_sync
        first = ws.receive_json()
        assert first["v"] == 2
        assert first["type"] == "state_sync"
        assert first["payload"]["active_profile"] == "default"

        # Ping -> Pong
        ws.send_json({"v": 2, "type": "ping", "ts": 100, "payload": {"client_ts": 100}})
        pong = ws.receive_json()
        assert pong["type"] == "pong"
        assert pong["payload"]["client_ts"] == 100

        # F2 settings_update -> broadcasts settings_sync with bumped revision
        ws.send_json(
            {
                "v": 2,
                "type": "settings_update",
                "payload": {
                    "profile_name": "default",
                    "base_revision": 1,
                    "settings": {"ui": {"alert_hold_sec": 4.2}},
                },
            }
        )
        sync = ws.receive_json()
        assert sync["type"] == "settings_sync"
        assert sync["payload"]["source"] == "companion"
        assert sync["payload"]["revision"] == 2
        assert sync["payload"]["settings"]["ui"]["alert_hold_sec"] == 4.2

        # Profile save & select
        ws.send_json(
            {
                "v": 2,
                "type": "profile_save",
                "payload": {"profile_name": "vertical", "settings": {"ui": {"alert_hold_sec": 2.0}}},
            }
        )
        psave = ws.receive_json()
        assert psave["type"] == "settings_sync"
        assert psave["payload"]["profile_name"] == "vertical"
        assert "vertical" in psave["payload"]["profiles"]

        # Earnings action
        ws.send_json(
            {
                "v": 2,
                "type": "earnings_action",
                "payload": {"action": "set_goal", "goal_cents": 25000},
            }
        )
        eupd = ws.receive_json()
        assert eupd["type"] == "earnings_update"
        assert eupd["payload"]["goal_cents"] == 25000

        # Invalid payload returns error frame
        ws.send_json({"v": 2, "type": "profile_select", "payload": {}})
        err = ws.receive_json()
        assert err["type"] == "error"
        assert err["payload"]["code"] == "invalid_payload"


def test_streamerbot_ws_end_to_end(client: TestClient):
    with client.websocket_connect("/ws/streamerbot") as ws:
        ws.send_json({"v": 2, "type": "hello", "payload": {"client": "streamerbot", "version": "0.2.4"}})
        ws.send_json({"v": 2, "type": "ping", "payload": {"client_ts": 555}})
        pong = ws.receive_json()
        assert pong["type"] == "pong" and pong["payload"]["client_ts"] == 555

        # Chat command -> receives chat_reply
        ws.send_json(
            {
                "v": 2,
                "type": "chat_message",
                "payload": {
                    "platform": "twitch",
                    "username": "ViewerOne",
                    "message": "!points",
                    "message_id": "m-1",
                },
            }
        )
        reply = ws.receive_json()
        assert reply["type"] == "chat_reply"
        assert reply["payload"]["platform"] == "twitch"
        assert "ViewerOne" in reply["payload"]["text"]

        # Donation -> receives tts_speak
        ws.send_json(
            {
                "v": 2,
                "type": "donation_event",
                "payload": {
                    "platform": "youtube",
                    "kind": "superchat",
                    "username": "SuperFan",
                    "amount_cents": 1000,
                    "message": "Great run!",
                    "event_id": "sc-ws-1",
                },
            }
        )
        tts = ws.receive_json()
        assert tts["type"] == "tts_speak"
        assert "SuperFan" in tts["payload"]["text"]


@pytest.mark.asyncio
async def test_companion_connect_sends_state_sync_before_concurrent_broadcast():
    """Regression test: state_sync must arrive before any concurrent broadcast."""
    import asyncio
    from hub.app.bridges.companion_ws import CompanionWSBridge

    sent_frames: list[dict] = []
    building = asyncio.Event()
    proceed = asyncio.Event()

    class DummyWS:
        async def accept(self) -> None:
            pass

        async def send_json(self, data: dict) -> None:
            sent_frames.append(data)

    async def slow_state_sync() -> dict:
        building.set()
        await proceed.wait()
        return {"active_profile": "default"}

    async def noop(payload: dict):
        return payload

    bridge = CompanionWSBridge(
        build_state_sync=slow_state_sync,
        on_settings_update=noop,
        on_profile_select=noop,
        on_profile_save=noop,
        on_profile_delete=lambda _p: asyncio.sleep(0, result=True),
        on_earnings_action=noop,
    )

    ws = DummyWS()
    connect_task = asyncio.create_task(bridge.connect(ws))
    await building.wait()
    # Fire a concurrent broadcast while state_sync is still building
    await bridge.broadcast("connection_status", {"streamerbot_connected": True})
    proceed.set()
    await connect_task
    # Broadcast after connect completes DOES reach the client
    await bridge.broadcast("connection_status", {"streamerbot_connected": True})

    assert len(sent_frames) == 2
    assert sent_frames[0]["type"] == "state_sync"
    assert sent_frames[1]["type"] == "connection_status"

