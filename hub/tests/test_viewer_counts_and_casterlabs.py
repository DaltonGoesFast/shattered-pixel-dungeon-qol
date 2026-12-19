"""Unit tests for Casterlabs KOI v2 RICH_MESSAGE TikTok routing & ViewerCountsService."""
from __future__ import annotations

from pathlib import Path
from typing import Any

import httpx
import pytest

from hub.app.bridges.casterlabs_ws import (
    extract_koi_message_text,
    extract_koi_viewer_counts,
    extract_youtube_live_video_id,
)
from hub.app.bridges.viewer_counts import (
    ViewerCountsService,
    _normalize_twitch_channel,
    _sanitize_error,
)
from hub.app.config import HubSettings, load_settings, parse_env_file
from hub.app.event_bus import capture_dispatches
from hub.app.runtime import HubRuntime


# ---------------------------------------------------------------------------
# Casterlabs KOI v2 (RICH_MESSAGE / fragments / donations / KOI_STATICS)
# ---------------------------------------------------------------------------


def test_extract_koi_message_text_handles_rich_message_variants():
    # Modern KOI v2 RichMessageEvent: `raw` + `fragments` (no `message`)
    assert (
        extract_koi_message_text(
            {
                "event_type": "RICH_MESSAGE",
                "raw": "  !fard  ",
                "fragments": [{"type": "TEXT", "raw": "!fard", "text": "!fard"}],
            }
        )
        == "!fard"
    )
    # Empty `fragments` falls back cleanly to `raw`
    assert extract_koi_message_text({"raw": "!spawn rat", "fragments": []}) == "!spawn rat"
    # Missing `raw` falls back to joining `fragments` (`text` or `raw`)
    assert (
        extract_koi_message_text(
            {
                "fragments": [
                    {"type": "TEXT", "text": "!spawn "},
                    {"type": "TEXT", "raw": "crab"},
                ]
            }
        )
        == "!spawn crab"
    )
    # Legacy `message` field still takes precedence
    assert extract_koi_message_text({"message": "!points"}) == "!points"


@pytest.mark.asyncio
async def test_casterlabs_rich_message_tiktok_commands_and_dedup(hub_runtime: HubRuntime):
    # Twitch / YouTube RICH_MESSAGE MUST be ignored (strict dedup with Streamer.bot)
    tw_res = await hub_runtime.casterlabs_ws.handle_koi_event(
        {
            "event_type": "RICH_MESSAGE",
            "streamer": {"platform": "TWITCH"},
            "sender": {"platform": "TWITCH", "username": "tw_viewer", "displayname": "TwViewer"},
            "raw": "!fard",
            "fragments": [{"type": "TEXT", "raw": "!fard", "text": "!fard"}],
            "donations": [],
            "id": "tw-rm-1",
        }
    )
    assert tw_res.get("ignored") is True

    yt_res = await hub_runtime.casterlabs_ws.handle_koi_event(
        {
            "event_type": "RICH_MESSAGE",
            "streamer": {"platform": "YOUTUBE"},
            "sender": {"platform": "YOUTUBE", "username": "yt_viewer", "displayname": "YtViewer"},
            "raw": "!points",
            "fragments": [{"type": "TEXT", "raw": "!points", "text": "!points"}],
            "donations": [{"type": "YOUTUBE_SUPER_CHAT", "name": "Super Chat", "currency": "USD", "amount": 5.0, "count": 1}],
            "id": "yt-rm-1",
        }
    )
    assert yt_res.get("ignored") is True
    assert (await hub_runtime.earnings.get_snapshot())["total_cents"] == 0

    # TikTok RICH_MESSAGE `!fard` via full KOI packet wrapper executes economy & plays SFX!
    with capture_dispatches() as cap_fard:
        await hub_runtime.casterlabs_ws.handle_packet(
            {
                "type": "KOI",
                "data": {
                    "event_type": "RICH_MESSAGE",
                    "streamer": {"platform": "TIKTOK"},
                    "sender": {
                        "platform": "TIKTOK",
                        "id": "tt-u1",
                        "username": "tt_hero",
                        "displayname": "TikTokHero",
                        "roles": [],
                    },
                    "raw": "!fard",
                    "fragments": [{"type": "TEXT", "raw": "!fard", "text": "!fard"}],
                    "donations": [],
                    "attributes": ["FIRST_TIME_CHATTER"],
                    "id": "tt-rm-1",
                    "meta_id": "tt-meta-1",
                },
            }
        )
    assert any(m["type"] == "play_sfx" and m["payload"]["sound_id"] == "fard" for m in cap_fard.companion_messages)
    assert any(
        m["type"] == "welcome_toast" and m["payload"]["platform"] == "tiktok" and m["payload"]["username"] == "TikTokHero"
        for m in cap_fard.companion_messages
    )
    assert not any(m["type"] == "chat_reply" for m in cap_fard.streamerbot_messages)

    # Viewer was created in SQLite with first-words bonus points
    viewer = await hub_runtime.db.get_viewer("tiktok", "TikTokHero")
    assert viewer is not None
    assert viewer["chat_points"] >= 50

    # TikTok RICH_MESSAGE `!points` works cleanly (returns balance, suppresses read-only chat_reply)
    with capture_dispatches() as cap_pts:
        pts_res = await hub_runtime.casterlabs_ws.handle_koi_event(
            {
                "event_type": "RICH_MESSAGE",
                "streamer": {"platform": "TIKTOK"},
                "sender": {"platform": "TIKTOK", "username": "tt_hero", "displayname": "TikTokHero"},
                "fragments": [{"type": "TEXT", "raw": "!points"}],
                "donations": [],
                "id": "tt-rm-2",
            }
        )
    assert pts_res["ok"] is True
    assert pts_res["command"] == "points"
    assert "TikTokHero" in pts_res["reply"]
    assert not any(m["type"] == "chat_reply" for m in cap_pts.streamerbot_messages)

    # TikTok RICH_MESSAGE `!spawn rat` reaches Game WS and emits command_result!
    async def fake_game_cmd(cmd: str, params: dict[str, Any]) -> dict[str, Any]:
        return {"type": f"{cmd}_result", "success": True, "monster": params.get("monster")}

    hub_runtime.economy._send_game_command = fake_game_cmd
    with capture_dispatches() as cap_spawn:
        spawn_res = await hub_runtime.casterlabs_ws.handle_koi_event(
            {
                "event_type": "RICH_MESSAGE",
                "streamer": {"platform": "TIKTOK"},
                "sender": {"platform": "TIKTOK", "username": "tt_hero", "displayname": "TikTokHero"},
                "raw": "!spawn rat",
                "fragments": [{"type": "TEXT", "raw": "!spawn rat", "text": "!spawn rat"}],
                "donations": [],
                "id": "tt-rm-3",
            }
        )
    assert spawn_res["ok"] is True
    assert spawn_res["command"] == "spawn"
    assert any(
        m["type"] == "command_result"
        and m["payload"]["platform"] == "tiktok"
        and m["payload"]["success"] is True
        and m["payload"]["monster"] == "rat"
        for m in cap_spawn.companion_messages
    )
    assert not any(m["type"] == "chat_reply" for m in cap_spawn.streamerbot_messages)


@pytest.mark.asyncio
async def test_casterlabs_rich_message_tiktok_gift_donation(hub_runtime: HubRuntime):
    with capture_dispatches() as cap:
        gift_res = await hub_runtime.casterlabs_ws.handle_koi_event(
            {
                "event_type": "RICH_MESSAGE",
                "streamer": {"platform": "TIKTOK"},
                "sender": {"platform": "TIKTOK", "username": "gifter1", "displayname": "TikTokGifter"},
                "raw": "",
                "fragments": [],
                "donations": [
                    {
                        "type": "TIKTOK_COINS",
                        "name": "Galaxy",
                        "currency": "TIKTOK_COINS",
                        "amount": 1000.0,
                        "count": 1,
                    }
                ],
                "id": "tt-rm-gift-1",
            }
        )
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


# ---------------------------------------------------------------------------
# Config & secrets.env parsing (UTF-8 BOM, whitespace trimming)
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
    assert settings.youtube_search_interval_sec == 300.0


def test_normalize_twitch_channel():
    assert _normalize_twitch_channel("@DaltonGoesFast ") == "daltongoesfast"
    assert _normalize_twitch_channel("https://twitch.tv/DaltonGoesFast") == "daltongoesfast"
    assert _normalize_twitch_channel("daltongoesfast") == "daltongoesfast"


# ---------------------------------------------------------------------------
# ViewerCountsService: KOI fallback, Twitch 401 retry, YouTube quota throttling,
# multi-stream summing, and secret-free error reporting
# ---------------------------------------------------------------------------


def _make_settings(tmp_path: Path, secrets: dict[str, str]) -> HubSettings:
    return HubSettings(
        data_dir=tmp_path,
        db_path=tmp_path / "hub.db",
        config_path=tmp_path / "config.json",
        secrets_path=tmp_path / "secrets.env",
        enable_outbound_bridges=False,
        secrets=dict(secrets),
    )


@pytest.mark.asyncio
async def test_viewer_counts_missing_creds_reports_diagnostic_and_accepts_koi_fallback(
    hub_runtime: HubRuntime,
):
    payload = await hub_runtime.viewer_counts.poll_once()
    assert payload["twitch"] == -1
    assert payload["youtube"] == -1
    assert payload["stale"]["twitch"] is False
    assert payload["stale"]["youtube"] is False
    assert "TWITCH_CLIENT_ID" in payload["errors"]["twitch"]
    assert "YOUTUBE_API_KEY" in payload["errors"]["youtube"]

    # KOI_STATICS provides fallback counts for Twitch & YouTube when direct keys are missing!
    await hub_runtime.casterlabs_ws.handle_packet(
        {
            "type": "KOI_STATICS",
            "data": {
                "viewerCounts": {"TIKTOK": 40, "TWITCH": 19, "YOUTUBE": 73},
                "streamStates": {
                    "TIKTOK": {"is_live": True},
                    "TWITCH": {"is_live": True},
                    "YOUTUBE": {"is_live": True},
                },
            },
        }
    )
    after = hub_runtime.viewer_counts.get_payload()
    assert after["tiktok"] == 40
    assert after["twitch"] == 19
    assert after["youtube"] == 73
    assert "twitch" not in after["errors"]
    assert "youtube" not in after["errors"]

    # VIEWER_COUNT KOI event also updates counts cleanly
    await hub_runtime.casterlabs_ws.handle_koi_event(
        {"event_type": "VIEWER_COUNT", "streamer": {"platform": "TIKTOK"}, "count": 55}
    )
    assert hub_runtime.viewer_counts.get_payload()["tiktok"] == 55


def test_extract_koi_viewer_counts_all_platforms():
    res = extract_koi_viewer_counts(
        {
            "viewerCounts": {"TIKTOK": 12, "TWITCH": 7, "YOUTUBE": {"concurrentViewers": 1, "viewers": 33}},
            "streamStates": {"TWITCH": {"is_live": False}},
        }
    )
    assert res["tiktok"] == (12, None)
    assert res["twitch"] == (0, False)
    assert res["youtube"] == (33, None)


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

    # First poll: Twitch gets 401 -> refreshes token -> retries -> 42; YouTube searches once & sums 30+15=45
    p1 = await vc.poll_once()
    assert p1["twitch"] == 42
    assert p1["youtube"] == 45
    assert p1["stale"] == {"twitch": False, "youtube": False, "tiktok": False}
    assert calls.count("/youtube/v3/search") == 1
    assert calls.count("/youtube/v3/videos") == 1

    # Direct API is healthy -> KOI_STATICS must NOT overwrite direct Twitch/YouTube counts
    await vc.update_from_koi("twitch", 999, True)
    await vc.update_from_koi("youtube", 888, True)
    assert vc.get_payload()["twitch"] == 42
    assert vc.get_payload()["youtube"] == 45

    # Second poll shortly after: YouTube MUST reuse cached video IDs (NO extra search.list 100-unit call!)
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
async def test_youtube_watch_page_fallback_when_koi_reports_zero(
    hub_runtime: HubRuntime, monkeypatch: pytest.MonkeyPatch
):
    vid, is_live = extract_youtube_live_video_id(
        {
            "streamStates": {
                "YOUTUBE": {
                    "is_live": True,
                    "thumbnail_url": "https://i.ytimg.com/vi/OHvH0pNkMw4/maxresdefault.jpg?v=e",
                }
            }
        }
    )
    assert vid == "OHvH0pNkMw4"
    assert is_live is True

    def handler(request: httpx.Request) -> httpx.Response:
        assert str(request.url) == "https://www.youtube.com/watch?v=OHvH0pNkMw4"
        return httpx.Response(
            200,
            text=(
                '..."videoViewCountRenderer":{"viewCount":{"runs":[{"text":"21"},'
                '{"text":" watching now"}]},"isLive":true,"originalViewCount":"21"}...'
            ),
        )

    transport = httpx.MockTransport(handler)
    orig_client = httpx.AsyncClient

    def mock_client(*args: Any, **kwargs: Any) -> httpx.AsyncClient:
        kwargs["transport"] = transport
        return orig_client(*args, **kwargs)

    monkeypatch.setattr(httpx, "AsyncClient", mock_client)

    # KOI reports live YouTube stream with thumbnail_url video ID, but viewerCounts.YOUTUBE == 0
    await hub_runtime.casterlabs_ws.handle_packet(
        {
            "type": "KOI_STATICS",
            "data": {
                "viewerCounts": {"TIKTOK": 3, "TWITCH": 3, "YOUTUBE": 0},
                "streamStates": {
                    "TIKTOK": {"is_live": True},
                    "TWITCH": {"is_live": True},
                    "YOUTUBE": {
                        "is_live": True,
                        "thumbnail_url": "https://i.ytimg.com/vi/OHvH0pNkMw4/maxresdefault.jpg?v=e",
                    },
                },
            },
        }
    )
    polled = await hub_runtime.viewer_counts.poll_once()
    assert polled["youtube"] == 21
    assert "youtube" not in polled["errors"]

    # Subsequent KOI_STATICS with YOUTUBE: 0 must NOT overwrite the watch-page count while live
    await hub_runtime.casterlabs_ws.handle_packet(
        {
            "type": "KOI_STATICS",
            "data": {
                "viewerCounts": {"TIKTOK": 4, "TWITCH": 3, "YOUTUBE": 0},
                "streamStates": {
                    "YOUTUBE": {
                        "is_live": True,
                        "thumbnail_url": "https://i.ytimg.com/vi/OHvH0pNkMw4/maxresdefault.jpg?v=e",
                    },
                },
            },
        }
    )
    assert hub_runtime.viewer_counts.get_payload()["youtube"] == 21

    # When KOI reports YouTube offline, count resets cleanly to 0
    await hub_runtime.casterlabs_ws.handle_packet(
        {
            "type": "KOI_STATICS",
            "data": {
                "viewerCounts": {"YOUTUBE": 0},
                "streamStates": {"YOUTUBE": {"is_live": False}},
            },
        }
    )
    assert hub_runtime.viewer_counts.get_payload()["youtube"] == 0
