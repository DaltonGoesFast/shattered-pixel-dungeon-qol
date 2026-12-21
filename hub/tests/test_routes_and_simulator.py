"""Tests for /api/streamdeck/*, /api/debug/simulate, /api/admin/*, and /points-config."""
from __future__ import annotations

from fastapi.testclient import TestClient


def test_health_and_web_ui(client: TestClient):
    r = client.get("/health")
    assert r.status_code == 200
    assert r.json()["ok"] is True

    page = client.get("/points-config")
    assert page.status_code == 200
    assert "SPD Stream Hub" in page.text


def test_all_streamdeck_endpoints(client: TestClient):
    # State
    st = client.get("/api/streamdeck/state").json()
    assert st["ok"] is True
    assert st["data"]["spend_enabled"] is True

    # Spend toggle / off / on
    r_tog = client.post("/api/streamdeck/spend/toggle", json={}).json()
    assert r_tog["ok"] is True and r_tog["data"]["enabled"] is False
    r_on = client.post("/api/streamdeck/spend/on", json={}).json()
    assert r_on["ok"] is True and r_on["data"]["enabled"] is True
    r_off = client.post("/api/streamdeck/spend/off", json={}).json()
    assert r_off["ok"] is True and r_off["data"]["enabled"] is False
    client.post("/api/streamdeck/spend/on", json={})

    # Promo duration + free + cancel-all
    r_dur = client.post("/api/streamdeck/promo/duration", json={"minutes": 7}).json()
    assert r_dur["ok"] is True and r_dur["data"]["default_free_minutes"] == 7

    r_free = client.post(
        "/api/streamdeck/promo/free",
        json={"cost_key": "cost_per_monster.rat", "minutes": None, "announce": True},
    ).json()
    assert r_free["ok"] is True
    assert any(p["key"] == "cost_per_monster.rat" for p in r_free["data"]["active"])

    r_cancel = client.post("/api/streamdeck/promo/cancel-all", json={}).json()
    assert r_cancel["ok"] is True and r_cancel["data"]["active"] == []

    # Double points start / extend / stop
    r_dp = client.post("/api/streamdeck/double-points", json={"action": "start", "minutes": 5}).json()
    assert r_dp["ok"] is True and r_dp["data"]["double_points"]["active"] is True
    r_dp_stop = client.post("/api/streamdeck/double-points", json={"action": "stop"}).json()
    assert r_dp_stop["ok"] is True and r_dp_stop["data"]["double_points"]["active"] is False

    # SFX
    r_sfx = client.post("/api/streamdeck/sfx", json={"sound_id": "fard", "volume_scale": 0.8}).json()
    assert r_sfx["ok"] is True and r_sfx["data"]["sound_id"] == "fard"

    # Profile switch (create then switch via Stream Deck)
    client.post("/api/admin/companion/profiles", json={"profile_name": "mainWaudio", "activate": False})
    r_prof = client.post("/api/streamdeck/profile/mainWaudio", json={}).json()
    assert r_prof["ok"] is True and r_prof["data"]["profile_name"] == "mainWaudio"
    r_missing = client.post("/api/streamdeck/profile/nonexistent", json={})
    assert r_missing.status_code == 404

    # Companion panel visibility toggles (starting_soon + nine_challenge_deaths)
    r_soon_1 = client.post("/api/streamdeck/companion/toggle", json={"target": "starting_soon"}).json()
    assert r_soon_1["ok"] is True and r_soon_1["data"]["enabled"] is True
    assert r_soon_1["data"]["key"] == "starting_soon_visible"
    r_soon_2 = client.post("/api/streamdeck/companion/toggle", json={"target": "starting_soon"}).json()
    assert r_soon_2["ok"] is True and r_soon_2["data"]["enabled"] is False

    r_deaths_1 = client.post(
        "/api/streamdeck/companion/toggle", json={"target": "nine_challenge_deaths", "action": "toggle"}
    ).json()
    assert r_deaths_1["ok"] is True and r_deaths_1["data"]["enabled"] is False
    r_deaths_on = client.post(
        "/api/streamdeck/companion/toggle", json={"target": "nine_challenge_deaths", "action": "on"}
    ).json()
    assert r_deaths_on["ok"] is True and r_deaths_on["data"]["enabled"] is True

    r_bad_target = client.post("/api/streamdeck/companion/toggle", json={"target": "unknown_panel"})
    assert r_bad_target.status_code == 400 and r_bad_target.json()["ok"] is False

    # Debug give/action returns 503 when game disconnected (no crash)
    r_give = client.post("/api/streamdeck/debug/give", json={"item": "PlateArmor", "quantity": 1, "level": 3})
    assert r_give.status_code == 503 and r_give.json()["ok"] is False
    r_heal = client.post("/api/streamdeck/debug/heal-all", json={})
    assert r_heal.status_code == 503 and r_heal.json()["ok"] is False


def test_offline_event_simulator_end_to_end(client: TestClient):
    # Give TestViewer points first
    client.post(
        "/api/admin/viewers/adjust",
        json={"platform": "twitch", "username": "TestViewer", "chat_points": 200},
    )

    # Simulate Twitch !spawn rat with mock_game_result (offline resolution!)
    r_sim = client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {"platform": "twitch", "username": "TestViewer", "message": "!spawn rat"},
            "mock_game_result": {"success": True, "monster": "rat"},
        },
    )
    assert r_sim.status_code == 200
    body = r_sim.json()
    assert body["ok"] is True
    dispatched = body["dispatched"]
    assert len(dispatched["game_commands"]) == 1
    assert dispatched["game_commands"][0]["command"] == "spawn"
    assert dispatched["game_commands"][0]["monster"] == "rat"
    assert any(m["type"] == "command_pending" for m in dispatched["companion_messages"])
    assert any(m["type"] == "command_result" and m["payload"]["success"] is True for m in dispatched["companion_messages"])
    assert any(m["type"] == "chat_reply" for m in dispatched["streamerbot_messages"])

    # Simulate TikTok chat !spawn crab -> NO chat_reply, YES companion_messages + game_command!
    client.post(
        "/api/admin/viewers/adjust",
        json={"platform": "tiktok", "username": "tt_hero", "chat_points": 200},
    )
    r_tt = client.post(
        "/api/debug/simulate",
        json={
            "source": "tiktok",
            "event_type": "chat",
            "payload": {
                "username": "tt_hero",
                "display_name": "TikTokHero",
                "message": "!spawn crab",
            },
            "mock_game_result": {"success": True, "monster": "crab"},
        },
    ).json()
    assert r_tt["ok"] is True
    assert any(m["type"] == "command_result" and m["payload"]["monster"] == "crab" for m in r_tt["dispatched"]["companion_messages"])
    assert r_tt["dispatched"]["streamerbot_messages"] == []

    # Legacy casterlabs source is rejected cleanly
    r_legacy = client.post(
        "/api/debug/simulate",
        json={"source": "casterlabs", "event_type": "koi_chat", "payload": {}},
    )
    assert r_legacy.status_code == 400

    # Simulate OBS scene change
    r_obs = client.post(
        "/api/debug/simulate",
        json={"source": "obs", "event_type": "obs_scene_changed", "payload": {"scene_name": "LIVE - PAUSE"}},
    ).json()
    assert r_obs["ok"] is True
    assert any(
        m["type"] == "obs_scene_changed" and m["payload"]["scene_name"] == "LIVE - PAUSE"
        for m in r_obs["dispatched"]["companion_messages"]
    )

    # Simulate Game hero_died (9 challenges)
    r_die = client.post(
        "/api/debug/simulate",
        json={"source": "game", "event_type": "hero_died", "payload": {"nine_challenge": True}},
    ).json()
    assert r_die["ok"] is True
    assert any(
        m["type"] == "counters_update" and m["payload"]["nine_challenge_deaths"] == 1
        for m in r_die["dispatched"]["companion_messages"]
    )
