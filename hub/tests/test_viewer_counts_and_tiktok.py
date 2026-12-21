"""Unit tests for native TikTokLiveBridge & ViewerCountsService."""
from __future__ import annotations

import asyncio
from pathlib import Path
from types import SimpleNamespace
from typing import Any

import httpx
import pytest

import hub.app.bridges.tiktok_live as tiktok_mod
from hub.app.bridges.tiktok_live import TikTokLiveBridge
from hub.app.bridges.viewer_counts import (
    ViewerCountsService,
    _normalize_twitch_channel,
    _sanitize_error,
)
from hub.app.config import HubSettings, load_settings, parse_env_file
from hub.app.event_bus import capture_dispatches
from hub.app.runtime import HubRuntime


def _make_settings(tmp_path: Path, secrets: dict[str, str] | None = None) -> HubSettings:
    return HubSettings(
        data_dir=tmp_path,
        db_path=tmp_path / "hub.db",
        config_path=tmp_path / "config.json",
        secrets_path=tmp_path / "secrets.env",
        enable_outbound_bridges=False,
        secrets=dict(secrets or {}),
    )


def _wire_bridge(rt: HubRuntime, *, username: str = "daltongoesfast", euler_key: str = "") -> tuple[TikTokLiveBridge, list[dict[str, Any]]]:
    inspector: list[dict[str, Any]] = []

    async def on_inspector(entry: dict[str, Any]) -> None:
        inspector.append(entry)

    async def on_donation(payload: dict[str, Any]) -> dict[str, Any]:
        return await rt.earnings.record_donation(
            platform=str(payload.get("platform") or "tiktok"),
            kind=str(payload.get("kind") or "tiktok_gift"),
            username=str(payload.get("username") or ""),
            amount_cents=payload.get("amount_cents"),
            count=int(payload.get("count", 1) or 1),
            tier=str(payload.get("tier") or ""),
            months=int(payload.get("months", 0) or 0),
            bits=int(payload.get("bits", 0) or 0),
            message=str(payload.get("message") or ""),
            gift_name=str(payload.get("gift_name") or ""),
            event_id=payload.get("event_id"),
        )

    bridge = TikTokLiveBridge(
        username=f"@{username}" if username else "",
        eulerstream_api_key=euler_key,
        tiktok_cents_per_coin=0.5,
        poll_interval_sec=1.0,
        on_tiktok_viewers=rt.viewer_counts.update_tiktok,
        on_chat_message=rt.economy.handle_chat_message,
        on_donation_event=on_donation,
        on_community_event=rt.economy.handle_community_event,
        on_inspector_event=on_inspector,
    )
    return bridge, inspector


# ---------------------------------------------------------------------------
# TikTokLiveBridge event normalization & economy/earnings integration
# ---------------------------------------------------------------------------


@pytest.mark.asyncio
async def test_tiktok_comment_normalization_emotes_badges_and_commands(hub_runtime: HubRuntime):
    captured_chat: list[dict[str, Any]] = []
    inspector: list[dict[str, Any]] = []

    async def capture_chat(payload: dict[str, Any]) -> dict[str, Any]:
        captured_chat.append(payload)
        return await hub_runtime.economy.handle_chat_message(payload)

    async def capture_inspector(entry: dict[str, Any]) -> None:
        inspector.append(entry)

    bridge = TikTokLiveBridge(
        username="@TestHost",
        on_chat_message=capture_chat,
        on_inspector_event=capture_inspector,
    )

    # Full CommentEvent mock with emotes, badges, role flags, and user color
    comment_event = SimpleNamespace(
        comment="!fard",
        is_first_words=True,
        common=SimpleNamespace(msg_id=987654321),
        user=SimpleNamespace(
            unique_id="tt_hero",
            nickname="TikTokHero",
            id=42001,
            color="#00ffaa",
            is_moderator=True,
            is_subscriber=True,
            badges=[
                SimpleNamespace(
                    name="Moderator",
                    badge_scene="MODERATOR",
                    image=SimpleNamespace(url_list=["https://cdn.example/mod.png"]),
                )
            ],
        ),
        emotes=[
            SimpleNamespace(
                index=0,
                start=0,
                end=4,
                emote=SimpleNamespace(
                    emote_id="emo_1",
                    image=SimpleNamespace(m_urls=["https://cdn.example/emo_1.png"]),
                ),
            )
        ],
    )

    with capture_dispatches() as cap_fard:
        res = await bridge.handle_comment_event(comment_event)

    assert res["ok"] is True
    assert len(captured_chat) == 1
    norm = captured_chat[0]
    assert norm["platform"] == "tiktok"
    assert norm["username"] == "tt_hero"
    assert norm["display_name"] == "TikTokHero"
    assert norm["user_id"] == "42001"
    assert norm["message"] == "!fard"
    assert norm["is_first_words"] is True
    assert norm["is_mod"] is True
    assert norm["is_broadcaster"] is False
    assert norm["is_subscriber"] is True
    assert norm["message_id"] == "987654321"
    assert norm["user_color"] == "#00ffaa"
    assert norm["emotes"] == [
        {
            "name": "emo_1",
            "url": "https://cdn.example/emo_1.png",
            "index": 0,
            "start": 0,
            "end": 4,
        }
    ]
    assert norm["badges"] == [{"name": "Moderator", "url": "https://cdn.example/mod.png"}]

    assert any(
        m["type"] == "play_sfx" and m["payload"]["sound_id"] == "fard"
        for m in cap_fard.companion_messages
    )
    assert any(
        m["type"] == "welcome_toast"
        and m["payload"]["platform"] == "tiktok"
        and m["payload"]["username"] == "TikTokHero"
        for m in cap_fard.companion_messages
    )
    assert not any(m["type"] == "chat_reply" for m in cap_fard.streamerbot_messages)

    assert inspector
    assert inspector[0]["direction"] == "in"
    assert inspector[0]["channel"] == "tiktok"
    assert inspector[0]["frame"]["event"] == "comment"

    # Broadcaster flag auto-detected from matching channel username
    host_event = SimpleNamespace(
        comment="!points",
        user=SimpleNamespace(unique_id="testhost", nickname="TestHost", id=1),
    )
    with capture_dispatches() as cap_pts:
        pts_res = await bridge.handle_comment_event(host_event)
    assert pts_res["ok"] is True
    assert pts_res["command"] == "points"
    assert captured_chat[-1]["is_broadcaster"] is True
    assert not any(m["type"] == "chat_reply" for m in cap_pts.streamerbot_messages)

    # Empty comment ignored cleanly
    empty_res = await bridge.handle_comment_event(
        SimpleNamespace(comment="   ", user=SimpleNamespace(unique_id="tt_hero"))
    )
    assert empty_res.get("ignored") is True


@pytest.mark.asyncio
async def test_tiktok_gift_streak_dedup_follow_viewers_and_live_end(hub_runtime: HubRuntime):
    bridge, inspector = _wire_bridge(hub_runtime)

    # 1. Mid-streak gift MUST be ignored
    streaking_evt = SimpleNamespace(
        streaking=True,
        repeat_count=3,
        gift=SimpleNamespace(name="Rose", diamond_count=1, streakable=True),
        user=SimpleNamespace(unique_id="gifter1", nickname="TikTokGifter"),
        common=SimpleNamespace(msg_id="gift-1"),
    )
    mid_res = await bridge.handle_gift_event(streaking_evt)
    assert mid_res.get("ignored") is True
    assert (await hub_runtime.earnings.get_snapshot())["total_cents"] == 0

    # 2. Final streak gift records exact amount_cents = round(diamond_count * repeat_count * 0.5)
    final_evt = SimpleNamespace(
        streaking=False,
        repeat_count=5,
        gift=SimpleNamespace(name="Galaxy", diamond_count=200, streakable=True),
        user=SimpleNamespace(unique_id="gifter1", nickname="TikTokGifter"),
        common=SimpleNamespace(msg_id="gift-2"),
    )
    with capture_dispatches() as cap:
        gift_res = await bridge.handle_gift_event(final_evt)
    assert gift_res["ok"] is True
    assert gift_res["amount_cents"] == 500
    assert any(
        m["type"] == "paid_notice" and m["payload"]["platform"] == "tiktok"
        for m in cap.companion_messages
    )
    assert any(
        m["type"] == "tts_speak" and "TikTokGifter" in m["payload"]["text"]
        for m in cap.streamerbot_messages
    )

    # 3. Non-streakable gift still processes immediately
    non_streak_evt = SimpleNamespace(
        streaking=False,
        repeat_count=1,
        gift=SimpleNamespace(name="Lion", diamond_count=100, streakable=False),
        user=SimpleNamespace(unique_id="gifter2", nickname="BigGifter"),
        common=SimpleNamespace(msg_id="gift-3"),
    )
    ns_res = await bridge.handle_gift_event(non_streak_evt)
    assert ns_res["ok"] is True
    assert ns_res["amount_cents"] == 50

    # 4. FollowEvent -> tiktok_follow community event
    follow_evt = SimpleNamespace(
        user=SimpleNamespace(unique_id="new_fol", nickname="NewFollower"),
        common=SimpleNamespace(msg_id="fol-1"),
    )
    fol_res = await bridge.handle_follow_event(follow_evt)
    assert fol_res["ok"] is True

    # 5. RoomUserSeqEvent -> updates viewer count live
    seq_res = await bridge.handle_room_user_seq_event(SimpleNamespace(m_total=47))
    assert seq_res["ok"] is True
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 47

    # 6. LiveEndEvent -> resets TikTok viewer count to 0 and returns to waiting
    end_res = await bridge.handle_live_end_event(SimpleNamespace())
    assert end_res["ok"] is True
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 0
    assert bridge.connected is False
    assert bridge.get_status()["status"] == "waiting"

    assert any(e["frame"]["event"] == "gift" for e in inspector)
    assert any(e["frame"]["event"] == "follow" for e in inspector)
    assert any(e["frame"]["event"] == "viewers" for e in inspector)
    assert any(e["frame"]["event"] == "live_end" for e in inspector)


@pytest.mark.asyncio
async def test_tiktok_status_manual_controls_and_auto_poll(monkeypatch: pytest.MonkeyPatch):
    # Unconfigured bridge
    empty_bridge = TikTokLiveBridge(username="")
    st = empty_bridge.get_status()
    assert st == {
        "connected": False,
        "status": "unconfigured",
        "username": "",
        "auto_connect": True,
        "has_euler_key": False,
        "last_error": "",
    }
    res_unconf = await empty_bridge.connect_now()
    assert res_unconf["ok"] is False

    # Mock TikTokLiveClient & WebDefaults
    created_clients: list[Any] = []
    live_flag = {"live": False}
    conn_changes: list[bool] = []

    class FakeWebDefaults:
        tiktok_sign_api_key = ""

    class FakeClient:
        def __init__(self, unique_id: str):
            self.unique_id = unique_id
            self.listeners: dict[Any, list[Any]] = {}
            self.disconnected = False
            created_clients.append(self)

        def add_listener(self, event_cls: Any, fn: Any) -> None:
            self.listeners.setdefault(event_cls, []).append(fn)

        async def is_live(self) -> bool:
            return live_flag["live"]

        async def connect(self) -> None:
            for fn in self.listeners.get(tiktok_mod.ConnectEvent, []):
                await fn(SimpleNamespace())
            await asyncio.sleep(5)

        async def disconnect(self) -> None:
            self.disconnected = True

    monkeypatch.setattr(tiktok_mod, "_TIKTOK_LIVE_AVAILABLE", True)
    monkeypatch.setattr(tiktok_mod, "TikTokLiveClient", FakeClient)
    monkeypatch.setattr(tiktok_mod, "WebDefaults", FakeWebDefaults)
    monkeypatch.setattr(tiktok_mod, "ConnectEvent", "ConnectEvent")
    monkeypatch.setattr(tiktok_mod, "DisconnectEvent", "DisconnectEvent")
    monkeypatch.setattr(tiktok_mod, "CommentEvent", "CommentEvent")
    monkeypatch.setattr(tiktok_mod, "GiftEvent", "GiftEvent")
    monkeypatch.setattr(tiktok_mod, "FollowEvent", "FollowEvent")
    monkeypatch.setattr(tiktok_mod, "RoomUserSeqEvent", "RoomUserSeqEvent")
    monkeypatch.setattr(tiktok_mod, "LiveEndEvent", "LiveEndEvent")

    async def on_conn(val: bool) -> None:
        conn_changes.append(val)

    bridge = TikTokLiveBridge(
        username="@StreamerName",
        eulerstream_api_key="SECRET_EULER_KEY",
        poll_interval_sec=1.0,
        on_connection_change=on_conn,
    )
    assert bridge.get_status()["has_euler_key"] is True
    assert bridge.get_status()["username"] == "StreamerName"

    # Toggle auto-connect off -> disconnected, then on -> waiting
    bridge.set_auto_connect(False)
    assert bridge.get_status()["status"] == "disconnected"
    bridge.set_auto_connect(True)
    assert bridge.get_status()["status"] == "waiting"

    # connect_now while offline returns ok=False & keeps status=waiting
    offline_res = await bridge.connect_now()
    assert offline_res["ok"] is False
    assert offline_res["status"] == "waiting"
    assert FakeWebDefaults.tiktok_sign_api_key == "SECRET_EULER_KEY"

    # Flip live=True and connect_now -> connects cleanly
    live_flag["live"] = True
    ok_res = await bridge.connect_now()
    assert ok_res["ok"] is True
    await asyncio.sleep(0.05)
    assert bridge.connected is True
    assert bridge.get_status()["status"] == "connected"
    assert conn_changes[-1] is True

    # disconnect_now -> cleanly disconnects and stays disconnected
    disc_res = await bridge.disconnect_now()
    assert disc_res["ok"] is True
    assert bridge.connected is False
    assert disc_res["status"] == "disconnected"
    assert created_clients[-1].disconnected is True

    # Start poll loop with auto_connect=True -> connects automatically
    bridge.set_auto_connect(True)
    bridge.start()
    await asyncio.sleep(0.05)
    assert bridge.connected is True
    await bridge.stop()
    assert bridge.connected is False


@pytest.mark.asyncio
async def test_tiktok_simulated_events_all_types(hub_runtime: HubRuntime):
    bridge, inspector = _wire_bridge(hub_runtime)

    chat_res = await bridge.handle_simulated_event(
        "chat", {"username": "sim_tt", "display_name": "SimTT", "message": "!fard"}
    )
    assert chat_res["ok"] is True

    gift_res = await bridge.handle_simulated_event(
        "gift", {"username": "sim_tt", "diamond_count": 100, "count": 2, "gift_name": "Corgi"}
    )
    assert gift_res["ok"] is True
    assert gift_res["amount_cents"] == 100

    don_res = await bridge.handle_simulated_event(
        "donation", {"username": "sim_tt", "amount_cents": 250, "gift_name": "Rocket"}
    )
    assert don_res["ok"] is True
    assert don_res["amount_cents"] == 250

    fol_res = await bridge.handle_simulated_event("follow", {"username": "sim_fol"})
    assert fol_res["ok"] is True

    view_res = await bridge.handle_simulated_event("viewers", {"count": 88})
    assert view_res["ok"] is True
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 88

    end_res = await bridge.handle_simulated_event("live_end", {})
    assert end_res["ok"] is True
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 0

    bad_res = await bridge.handle_simulated_event("unknown_type", {})
    assert bad_res["ok"] is False
    assert len(inspector) == 6


@pytest.mark.asyncio
async def test_tiktok_error_redacts_euler_key():
    bridge = TikTokLiveBridge(username="test", eulerstream_api_key="MY_TOP_SECRET_EULER_KEY")
    bridge._set_error("Failed with key MY_TOP_SECRET_EULER_KEY")
    assert "MY_TOP_SECRET_EULER_KEY" not in bridge.get_status()["last_error"]
    assert "[REDACTED]" in bridge.get_status()["last_error"]


# ---------------------------------------------------------------------------
# Config & secrets.env parsing
# ---------------------------------------------------------------------------


def test_parse_env_file_handles_utf8_bom_and_whitespace(tmp_path: Path):
    env_file = tmp_path / "secrets.env"
    env_file.write_bytes(
        b"\xef\xbb\xbf"
        b"TWITCH_CLIENT_ID = my_client_id \n"
        b'TWITCH_CLIENT_SECRET="my_secret"\n'
        b"TWITCH_CHANNEL = @DaltonGoesFast \n"
        b"YOUTUBE_API_KEY=yt_test_key\n"
        b"YOUTUBE_CHANNEL_ID=UC123456\n"
        b"TIKTOK_USERNAME = @DaltonGoesTT \n"
        b'EULERSTREAM_API_KEY = "euler_123"\n'
    )
    parsed = parse_env_file(env_file)
    assert parsed["TWITCH_CLIENT_ID"] == "my_client_id"
    assert parsed["TWITCH_CLIENT_SECRET"] == "my_secret"

    settings = load_settings(data_dir=tmp_path, enable_outbound_bridges=False)
    assert settings.twitch_client_id == "my_client_id"
    assert settings.twitch_client_secret == "my_secret"
    assert settings.twitch_channel == "@DaltonGoesFast"
    assert settings.youtube_api_key == "yt_test_key"
    assert settings.youtube_channel_id == "UC123456"
    assert settings.tiktok_username == "DaltonGoesTT"
    assert settings.eulerstream_api_key == "euler_123"
    assert settings.youtube_search_interval_sec == 300.0


def test_normalize_twitch_channel():
    assert _normalize_twitch_channel("@DaltonGoesFast ") == "daltongoesfast"
    assert _normalize_twitch_channel("https://twitch.tv/DaltonGoesFast") == "daltongoesfast"
    assert _normalize_twitch_channel("daltongoesfast") == "daltongoesfast"


# ---------------------------------------------------------------------------
# ViewerCountsService
# ---------------------------------------------------------------------------


@pytest.mark.asyncio
async def test_viewer_counts_missing_creds_and_tiktok_update(hub_runtime: HubRuntime):
    payload = await hub_runtime.viewer_counts.poll_once()
    assert payload["twitch"] == -1
    assert payload["youtube"] == -1
    assert payload["stale"]["twitch"] is False
    assert payload["stale"]["youtube"] is False
    assert "TWITCH_CLIENT_ID" in payload["errors"]["twitch"]
    assert "YOUTUBE_API_KEY" in payload["errors"]["youtube"]

    # update_tiktok works authoritatively and clears any stale flag
    await hub_runtime.viewer_counts.update_tiktok(55, True)
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 55
    await hub_runtime.viewer_counts.update_tiktok(55, False)
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 0

    # Casterlabs KOI helpers are removed
    assert not hasattr(hub_runtime.viewer_counts, "update_from_koi")
    assert not hasattr(hub_runtime.viewer_counts, "update_youtube_stream_hint")


@pytest.mark.asyncio
async def test_viewer_counts_twitch_401_retry_and_youtube_quota_throttle(
    tmp_path: Path, monkeypatch: pytest.MonkeyPatch
):
    settings = _make_settings(
        tmp_path,
        {
            "TWITCH_CLIENT_ID": "cid_test",
            "TWITCH_CLIENT_SECRET": "csec_test",
            "TWITCH_CHANNEL": "@TestStreamer",
            "YOUTUBE_API_KEY": "SUPER_SECRET_YT_KEY_DO_NOT_LEAK",
            "YOUTUBE_CHANNEL_ID": "UC_TEST_CHAN",
        },
    )
    vc = ViewerCountsService(settings)

    calls: list[str] = []
    twitch_attempts = {"count": 0}

    def handler(request: httpx.Request) -> httpx.Response:
        url = str(request.url)
        calls.append(request.url.path)
        if request.url.host == "id.twitch.tv":
            token = "tok_new" if twitch_attempts["count"] > 0 else "tok_stale"
            return httpx.Response(200, json={"access_token": token, "expires_in": 3600})
        if request.url.host == "api.twitch.tv":
            assert request.url.params.get("user_login") == "teststreamer"
            twitch_attempts["count"] += 1
            if request.headers.get("Authorization") == "Bearer tok_stale":
                return httpx.Response(401, json={"error": "Unauthorized", "message": "Invalid OAuth token"})
            return httpx.Response(200, json={"data": [{"viewer_count": 42}]})
        if request.url.path == "/youtube/v3/search":
            return httpx.Response(
                200,
                json={
                    "items": [
                        {"id": {"videoId": "vid_horiz"}},
                        {"id": {"videoId": "vid_vert"}},
                    ]
                },
            )
        if request.url.path == "/youtube/v3/videos":
            assert request.url.params.get("id") == "vid_horiz,vid_vert"
            return httpx.Response(
                200,
                json={
                    "items": [
                        {"id": "vid_horiz", "liveStreamingDetails": {"concurrentViewers": "30"}},
                        {"id": "vid_vert", "liveStreamingDetails": {"concurrentViewers": "15"}},
                    ]
                },
            )
        raise AssertionError(f"Unexpected URL: {url}")

    transport = httpx.MockTransport(handler)
    orig_client = httpx.AsyncClient

    def mock_client(*args: Any, **kwargs: Any) -> httpx.AsyncClient:
        kwargs["transport"] = transport
        return orig_client(*args, **kwargs)

    monkeypatch.setattr(httpx, "AsyncClient", mock_client)

    p1 = await vc.poll_once()
    assert p1["twitch"] == 42
    assert p1["youtube"] == 45
    assert p1["stale"] == {"twitch": False, "youtube": False, "tiktok": False}
    assert calls.count("/youtube/v3/search") == 1
    assert calls.count("/youtube/v3/videos") == 1

    p2 = await vc.poll_once()
    assert p2["youtube"] == 45
    assert calls.count("/youtube/v3/search") == 1
    assert calls.count("/youtube/v3/videos") == 2


def test_sanitize_error_never_leaks_youtube_api_key():
    req = httpx.Request(
        "GET",
        "https://www.googleapis.com/youtube/v3/search?channelId=UC123&key=SECRET_API_KEY_12345",
    )
    resp = httpx.Response(
        403,
        request=req,
        json={
            "error": {
                "code": 403,
                "message": "The request cannot be completed because you have exceeded your quota.",
                "errors": [{"reason": "quotaExceeded"}],
            }
        },
    )
    exc = httpx.HTTPStatusError("403 Forbidden", request=req, response=resp)
    sanitized = _sanitize_error(exc)
    assert "SECRET_API_KEY_12345" not in sanitized
    assert "HTTP 403" in sanitized
    assert "quotaExceeded" in sanitized


@pytest.mark.asyncio
async def test_youtube_watch_page_fallback_helper(tmp_path: Path):
    vc = ViewerCountsService(_make_settings(tmp_path))

    def handler(request: httpx.Request) -> httpx.Response:
        assert str(request.url) == "https://www.youtube.com/watch?v=OHvH0pNkMw4"
        return httpx.Response(
            200,
            text=(
                '..."videoViewCountRenderer":{"viewCount":{"runs":[{"text":"21"},'
                '{"text":" watching now"}]},"isLive":true,"originalViewCount":"21"}...'
            ),
        )

    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
        await vc._poll_youtube_watch_page(client, "OHvH0pNkMw4")

    assert vc.get_payload()["youtube"] == 21
    assert "youtube" not in vc.get_payload()["errors"]
