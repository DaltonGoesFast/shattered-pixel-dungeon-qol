"""Tests for ChatOverlayService, /ws/chat, /api/admin/chat-overlay/*, and /api/admin/tiktok/*."""
from __future__ import annotations

import pytest
from fastapi.testclient import TestClient

from hub.app.runtime import HubRuntime
from hub.app.services.chat_overlay import (
    DEFAULT_CHAT_OVERLAY_CONFIG,
    HISTORY_MAX_LEN,
    _normalize_badges,
    _normalize_emotes,
    normalize_command_list,
    resolve_member_badge_url,
    scan_yt_badges,
    scan_yt_emotes,
)


def test_assets_copied_and_scanned():
    yt_emotes = scan_yt_emotes()
    emote_names = {e["name"] for e in yt_emotes}
    assert len(yt_emotes) == 9
    assert {"GOOD", "ZeldaPog", "DerpMage", "AmuletBack", "DaltonPog", "DaltonW", "huntress", "winston", "baldton"}.issubset(emote_names)
    assert all(e["url"].startswith("/static/assets/yt_emotes/") for e in yt_emotes)

    yt_badges = scan_yt_badges()
    assert len(yt_badges) == 5
    assert resolve_member_badge_url(0, yt_badges).endswith("member_0m_cloth.png")
    assert resolve_member_badge_url(1, yt_badges).endswith("member_1m_leather.png")
    assert resolve_member_badge_url(2, yt_badges).endswith("member_2m_chain.png")
    assert resolve_member_badge_url(5, yt_badges).endswith("member_2m_chain.png")
    assert resolve_member_badge_url(6, yt_badges).endswith("member_6m_scale.png")
    assert resolve_member_badge_url(11, yt_badges).endswith("member_6m_scale.png")
    assert resolve_member_badge_url(12, yt_badges).endswith("member_12m_plate.png")
    assert resolve_member_badge_url(24, yt_badges).endswith("member_12m_plate.png")

    from hub.app.config import WEB_ROOT
    for crown_file in ("crown.png", "crown_silver.png", "crown_bronze.png", "crown_heat.png"):
        assert (WEB_ROOT / "assets" / "crowns" / crown_file).is_file()
    assert (WEB_ROOT / "assets" / "fonts" / "pixel_font.ttf").is_file()


def test_normalize_command_list():
    assert normalize_command_list(["!Spawn", "spawn", "  !FARD ", "", "points"]) == ["spawn", "fard", "points"]
    assert normalize_command_list("!spawn, fard !Points, ") == ["spawn", "fard", "points"]
    assert normalize_command_list(None) == []


@pytest.mark.asyncio
async def test_config_persistence_and_deep_merge(hub_runtime: HubRuntime):
    initial = await hub_runtime.chat_overlay.get_config()
    assert initial == DEFAULT_CHAT_OVERLAY_CONFIG

    updated = await hub_runtime.chat_overlay.update_config({
        "shared": {
            "font_family": "Custom",
            "command_whitelist": ["!Spawn", "SPAWN", "", "!fard"],
            "reply_whitelist": ["!Points", "points", "  "],
            "platform_colors": {"twitch": "#112233"},
        },
        "slots": {
            "vertical": {"fade_sec": 35, "max_messages": 8},
        },
    })
    assert updated["shared"]["font_family"] == "Custom"
    assert updated["shared"]["text_color"] == "#f4f6fb"  # preserved
    assert updated["shared"]["command_whitelist"] == ["spawn", "fard"]
    assert updated["shared"]["reply_whitelist"] == ["points"]
    assert updated["shared"]["platform_colors"] == {
        "twitch": "#112233",
        "youtube": "#ff4e45",
        "tiktok": "#fe2c55",
    }
    assert updated["slots"]["vertical"]["fade_sec"] == 35
    assert updated["slots"]["vertical"]["font_size_px"] == 18  # preserved
    assert updated["slots"]["main"]["max_messages"] == 30  # preserved

    # Persisted in SQLite
    reloaded = await hub_runtime.chat_overlay.get_config()
    assert reloaded == updated

    # Reset restores defaults
    reset_cfg = await hub_runtime.chat_overlay.reset_config()
    assert reset_cfg == DEFAULT_CHAT_OVERLAY_CONFIG


@pytest.mark.asyncio
async def test_crowns_mapping_and_chat_enrichment(hub_runtime: HubRuntime):
    crowns = await hub_runtime.chat_overlay.update_crowns({
        "sprint": {
            "top": [
                {"rank": 1, "username": "Alice", "xp": 100},
                {"rank": 2, "username": "Bob", "xp": 75},
                {"rank": 3, "username": "Carol", "xp": 50},
                {"rank": 4, "username": "Dave", "xp": 25},
            ]
        },
        "heat": {"has_leader": True, "username": "Alice", "xp": 80},
    })
    assert crowns == {
        "alice": ["gold", "heat"],
        "bob": ["silver"],
        "carol": ["bronze"],
    }

    # YouTube member tenure tracking
    await hub_runtime.chat_overlay.record_youtube_member_months("Alice", 6)
    await hub_runtime.chat_overlay.update_config({"shared": {"yt_emote_prefix": "spd_"}})

    item = await hub_runtime.chat_overlay.publish_chat({
        "platform": "youtube",
        "username": "Alice",
        "display_name": "Alice",
        "message": "Let's go :spd_GOOD: and :DaltonPog:!",
        "is_subscriber": True,
        "is_first_words": False,
    })
    assert item is not None
    assert item["crowns"] == ["gold", "heat"]
    assert item["member_badge_url"].endswith("member_6m_scale.png")
    assert [e["name"] for e in item["emotes"]] == ["GOOD", "DaltonPog"]
    assert item["emotes"][0]["url"].endswith("/GOOD.png")
    assert item["emotes"][1]["url"].endswith("/DaltonPog.png")

    # Lower month update should not downgrade stored tenure
    await hub_runtime.chat_overlay.record_youtube_member_months("Alice", 2)
    assert await hub_runtime.chat_overlay.get_youtube_member_months("Alice") == 6

    # Bot echo suppression
    echo = await hub_runtime.chat_overlay.publish_chat({
        "platform": "twitch",
        "username": hub_runtime.settings.bot_username,
        "message": "raw echo",
    })
    assert echo is None


@pytest.mark.asyncio
async def test_command_and_tagged_bot_reply_path(hub_runtime: HubRuntime):
    # Twitch !points -> viewer message + tagged bot reply (reply_cmd == "points")
    await hub_runtime._handle_inbound_chat({
        "platform": "twitch",
        "username": "CasterFan",
        "display_name": "CasterFan",
        "message": "!points",
    })
    history = list(hub_runtime.chat_overlay._history)
    chat_items = [f["item"] for f in history if f["type"] == "chat_message"]
    assert len(chat_items) == 2
    assert chat_items[0]["is_command"] is True
    assert chat_items[0]["command_name"] == "points"
    assert chat_items[0]["is_bot"] is False
    assert chat_items[1]["is_bot"] is True
    assert chat_items[1]["reply_cmd"] == "points"
    assert chat_items[1]["platform"] == "twitch"

    # History capped at HISTORY_MAX_LEN
    for i in range(HISTORY_MAX_LEN + 10):
        await hub_runtime.chat_overlay.publish_chat({
            "platform": "twitch",
            "username": f"User{i}",
            "message": f"msg {i}",
        })
    assert len(hub_runtime.chat_overlay._history) == HISTORY_MAX_LEN


def test_ws_chat_init_live_fanout_and_rest_api(client: TestClient):
    # GET /api/admin/chat-overlay
    r_get = client.get("/api/admin/chat-overlay")
    assert r_get.status_code == 200
    body = r_get.json()
    assert body["ok"] is True
    assert len(body["yt_emotes"]) == 9
    assert len(body["yt_badges"]) == 5
    assert "tiktok" in body
    assert body["urls"]["main"].endswith("/chat-overlay?slot=main")
    assert body["urls"]["vertical"].endswith("/chat-overlay?slot=vertical")

    # GET /api/admin/state includes tiktok & chat_overlay_urls & tiktok_connected
    r_state = client.get("/api/admin/state").json()
    assert "tiktok" in r_state
    assert "chat_overlay_urls" in r_state
    assert "tiktok_connected" in r_state["connections"]
    assert "casterlabs_connected" not in r_state["connections"]

    with client.websocket_connect("/ws/chat") as ws:
        init_frame = ws.receive_json()
        assert init_frame["type"] == "init"
        assert "config" in init_frame
        assert "crowns" in init_frame
        assert len(init_frame["yt_emotes"]) == 9
        assert init_frame["history"] == []

        # PUT /api/admin/chat-overlay broadcasts config_sync
        r_put = client.put(
            "/api/admin/chat-overlay",
            json={"config": {"shared": {"animation": "fade", "command_whitelist": ["!spawn"]}}},
        )
        assert r_put.status_code == 200
        assert r_put.json()["config"]["shared"]["animation"] == "fade"
        sync_frame = ws.receive_json()
        assert sync_frame["type"] == "config_sync"
        assert sync_frame["config"]["shared"]["command_whitelist"] == ["spawn"]

        # POST /api/admin/chat-overlay/test (every kind)
        r_cmd = client.post(
            "/api/admin/chat-overlay/test",
            json={"kind": "command", "command_name": "summon"},
        )
        assert r_cmd.status_code == 200
        f_cmd = ws.receive_json()
        assert f_cmd["type"] == "chat_message"
        assert f_cmd["item"]["is_command"] is True
        assert f_cmd["item"]["command_name"] == "summon"

        r_bot = client.post(
            "/api/admin/chat-overlay/test",
            json={"kind": "bot_reply", "command_name": "summon"},
        )
        assert r_bot.status_code == 200
        f_bot = ws.receive_json()
        assert f_bot["type"] == "chat_message"
        assert f_bot["item"]["is_bot"] is True
        assert f_bot["item"]["reply_cmd"] == "summon"

        r_crown = client.post("/api/admin/chat-overlay/test", json={"kind": "crown"})
        assert r_crown.status_code == 200
        f_crown = ws.receive_json()
        assert f_crown["item"]["crowns"] == ["gold", "heat"]

        r_yt = client.post("/api/admin/chat-overlay/test", json={"kind": "yt_emote"})
        assert r_yt.status_code == 200
        f_yt = ws.receive_json()
        assert len(f_yt["item"]["emotes"]) == 3
        assert f_yt["item"]["member_badge_url"].endswith("member_12m_plate.png")

        r_gift = client.post("/api/admin/chat-overlay/test", json={"kind": "gift"})
        assert r_gift.status_code == 200
        assert ws.receive_json()["type"] == "chat_event"

        r_don = client.post("/api/admin/chat-overlay/test", json={"kind": "donation"})
        assert r_don.status_code == 200
        assert ws.receive_json()["type"] == "chat_event"

        r_fol = client.post("/api/admin/chat-overlay/test", json={"kind": "follow"})
        assert r_fol.status_code == 200
        assert ws.receive_json()["type"] == "chat_event"

        # first_words emits both chat_message and chat_event
        r_fw = client.post("/api/admin/chat-overlay/test", json={"kind": "first_words"})
        assert r_fw.status_code == 200
        f_fw_msg = ws.receive_json()
        f_fw_evt = ws.receive_json()
        assert f_fw_msg["type"] == "chat_message" and f_fw_msg["item"]["is_first_words"] is True
        assert f_fw_evt["type"] == "chat_event" and f_fw_evt["item"]["kind"] == "first_words"

        # Invalid test kind -> 400
        assert client.post("/api/admin/chat-overlay/test", json={"kind": "bogus"}).status_code == 400

        # Reset -> config_sync
        r_reset = client.post("/api/admin/chat-overlay/reset")
        assert r_reset.status_code == 200
        f_reset = ws.receive_json()
        assert f_reset["type"] == "config_sync"
        assert f_reset["config"]["shared"]["animation"] == "slide"

        # Clear -> clear_chat
        r_clear = client.post("/api/admin/chat-overlay/clear")
        assert r_clear.status_code == 200
        assert ws.receive_json() == {"type": "clear_chat"}

    # TikTok control REST endpoints
    r_auto = client.post("/api/admin/tiktok/auto-connect", json={"enabled": False})
    assert r_auto.status_code == 200
    assert r_auto.json()["tiktok"]["auto_connect"] is False
    r_auto_on = client.post("/api/admin/tiktok/auto-connect", json={"enabled": True})
    assert r_auto_on.status_code == 200
    assert r_auto_on.json()["tiktok"]["auto_connect"] is True
    r_disc = client.post("/api/admin/tiktok/disconnect")
    assert r_disc.status_code == 200
    assert r_disc.json()["ok"] is True


def test_normalize_emotes_and_badges_urls_and_indices():
    emotes = _normalize_emotes([
        {"name": "LUL", "url": "//static-cdn.jtvnw.net/emoticons/v2/425618/default/dark/1.0"},
        {"name": "Kappa", "url": "http://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/1.0", "start": None, "end": None},
        {"name": "PogChamp", "url": "https://static-cdn.jtvnw.net/emoticons/v2/305954156/default/dark/1.0", "start": 0, "end": 7},
        {"name": "BadIdx", "url": "//cdn.example.com/bad.png", "start": "oops", "end": "nope"},
        {"name": "Empty", "url": ""},
    ])
    assert emotes == [
        {"name": "LUL", "url": "https://static-cdn.jtvnw.net/emoticons/v2/425618/default/dark/1.0", "start": -1, "end": -1},
        {"name": "Kappa", "url": "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/1.0", "start": -1, "end": -1},
        {"name": "PogChamp", "url": "https://static-cdn.jtvnw.net/emoticons/v2/305954156/default/dark/1.0", "start": 0, "end": 7},
        {"name": "BadIdx", "url": "https://cdn.example.com/bad.png", "start": -1, "end": -1},
    ]

    badges = _normalize_badges([
        {"name": "sub", "url": "//static-cdn.jtvnw.net/badges/v1/sub.png"},
        {"name": "mod", "url": "http://static-cdn.jtvnw.net/badges/v1/mod.png"},
        {"name": "local", "url": "/static/assets/yt_badges/member_1m_leather.png"},
        {"name": "empty", "url": "  "},
    ])
    assert badges == [
        {"name": "sub", "url": "https://static-cdn.jtvnw.net/badges/v1/sub.png"},
        {"name": "mod", "url": "https://static-cdn.jtvnw.net/badges/v1/mod.png"},
        {"name": "local", "url": "/static/assets/yt_badges/member_1m_leather.png"},
    ]


@pytest.mark.asyncio
async def test_publish_event_youtube_jewels_and_supersticker(hub_runtime: HubRuntime):
    j_multi = await hub_runtime.chat_overlay.publish_event({
        "kind": "youtube_jewels",
        "platform": "youtube",
        "username": "JewelFan",
        "amount_display": "$0.50",
        "gift_name": "Thumbs up",
        "count": 2,
    })
    assert j_multi["title"] == "YouTube Gift"
    assert j_multi["subtitle"] == "JewelFan sent 2x Thumbs up"

    j_single = await hub_runtime.chat_overlay.publish_event({
        "kind": "youtube_jewels",
        "platform": "youtube",
        "username": "JewelFan",
        "amount_display": "$0.25",
        "gift_name": "Heart",
        "count": 1,
    })
    assert j_single["title"] == "YouTube Gift"
    assert j_single["subtitle"] == "JewelFan sent Heart"

    j_anon = await hub_runtime.chat_overlay.publish_event({
        "kind": "youtube_jewels",
        "platform": "youtube",
        "username": "JewelFan",
        "amount_display": "$1.00",
    })
    assert j_anon["title"] == "YouTube Gift"
    assert j_anon["subtitle"] == "JewelFan sent $1.00"

    sticker = await hub_runtime.chat_overlay.publish_event({
        "kind": "supersticker",
        "platform": "youtube",
        "username": "StickerFan",
        "amount_display": "$2.00",
    })
    assert sticker["title"] == "Super Sticker"
    assert sticker["subtitle"] == "StickerFan sent $2.00"
