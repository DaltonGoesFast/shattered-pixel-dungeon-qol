"""Comprehensive tests for Contract A Admin REST API parity (/api/admin/*)."""
from __future__ import annotations

import csv
import io
import time
from typing import Any

from fastapi.testclient import TestClient

from hub.app.event_bus import capture_dispatches


def _seed_viewer(
    client: TestClient,
    username: str,
    *,
    platform: str = "twitch",
    chat_points: int = 0,
    donor_points: int = 0,
) -> dict[str, Any]:
    r = client.post(
        "/api/admin/viewers/adjust",
        json={
            "platform": platform,
            "username": username,
            "chat_points": chat_points,
            "donor_points": donor_points,
        },
    )
    assert r.status_code == 200
    return r.json()["viewer"]


def test_admin_state_extended_fields_and_economy_updates(client: TestClient):
    hub = client.app.state.hub

    st = client.get("/api/admin/state")
    assert st.status_code == 200
    data = st.json()

    # Verify all new top-level state keys
    assert data["death_cost"] == {
        "enabled": False,
        "deaths": 0,
        "multiplier": 1.0,
        "display": "OFF",
    }
    assert "session" in data
    assert data["session"]["pending_end"] is False
    assert data["session"]["retry_after_sec"] is None
    assert data["session"]["fard_used"] == []
    assert data["session"]["first_words"] == []
    assert data["viewer_undo_meta"]["available"] is False
    assert isinstance(data["bestiary_config"], dict)
    assert len(data["bestiary_config"]["levels"]) == 5

    # Spawn cost preview with depth=None -> base == costs, champion == 2x
    preview = data["spawn_cost_preview"]
    assert preview["depth"] is None
    assert preview["base"]["rat"] == 5
    assert preview["costs"]["rat"] == 5
    assert preview["champion"]["rat"] == 10
    assert len(preview["base"]) == 24

    # Set live game depth = 4 -> rat (native 1) discounted 50% (2), scorpio (native 23) +40% (112)
    hub.game_ws.snapshot = {"depth": 4}
    st2 = client.get("/api/admin/state").json()
    p2 = st2["spawn_cost_preview"]
    assert p2["depth"] == 4
    assert p2["costs"]["rat"] == 2
    assert p2["champion"]["rat"] == 4
    assert p2["costs"]["scorpio"] == 112
    assert p2["champion"]["scorpio"] == 224

    # PUT /api/admin/economy updates default_free_minutes + death_cost_inflation_enabled + pushes to game_ws
    pushed: list[tuple[str, dict[str, Any]]] = []

    async def fake_send_command(cmd: str, params: dict[str, Any] | None = None, **kwargs: Any) -> dict[str, Any]:
        pushed.append((cmd, dict(params or {})))
        return {"success": True}

    hub.game_ws.connected = True
    orig_send = hub.game_ws.send_command
    hub.game_ws.send_command = fake_send_command  # type: ignore[method-assign]
    try:
        r_upd = client.put(
            "/api/admin/economy",
            json={
                "default_free_minutes": 9,
                "death_cost_inflation_enabled": True,
                "spawn_scale": {"overall_power": 0.9},
                "play_along_catchup": {"enabled": True},
            },
        )
        assert r_upd.status_code == 200
        assert r_upd.json()["ok"] is True
        assert r_upd.json()["promos"]["default_free_minutes"] == 9
        assert any(cmd == "spawn_scale_config" for cmd, _ in pushed)
        assert any(cmd == "play_along_catchup_config" for cmd, _ in pushed)
    finally:
        hub.game_ws.connected = False
        hub.game_ws.send_command = orig_send  # type: ignore[method-assign]

    # Simulate 2 hero deaths -> death_cost becomes 2.25x, then reset back to 0
    client.post("/api/debug/simulate", json={"source": "game", "event_type": "hero_died", "payload": {}})
    client.post("/api/debug/simulate", json={"source": "game", "event_type": "hero_died", "payload": {}})
    dc_after = client.get("/api/admin/state").json()["death_cost"]
    assert dc_after["enabled"] is True
    assert dc_after["deaths"] == 2
    assert dc_after["multiplier"] == 2.25
    assert dc_after["display"] == "2.25x"

    r_reset = client.post("/api/admin/economy/death-cost/reset")
    assert r_reset.status_code == 200
    assert r_reset.json()["ok"] is True
    assert r_reset.json()["death_cost"]["deaths"] == 0
    assert r_reset.json()["death_cost"]["multiplier"] == 1.0


def test_viewer_bulk_operations_undo_csv_and_cpr(client: TestClient):
    _seed_viewer(client, "Alice", platform="twitch", chat_points=105, donor_points=50)
    _seed_viewer(client, "Bob", platform="youtube", chat_points=200, donor_points=10)
    _seed_viewer(client, "Carol", platform="tiktok", chat_points=30, donor_points=0)

    # Default limit supports up to 1000
    r_list = client.get("/api/admin/viewers?limit=1000")
    assert r_list.status_code == 200
    assert r_list.json()["count"] == 3

    # Chat-to-donor targeted (50% of Alice 105 -> floor 52)
    r_c2d = client.post(
        "/api/admin/viewers/chat-to-donor",
        json={"percent": 50, "targets": [{"platform": "twitch", "username": "Alice"}]},
    )
    assert r_c2d.status_code == 200
    body = r_c2d.json()
    assert body["ok"] is True
    assert body["affected"] == 1
    assert body["converted_total"] == 52
    assert body["viewer_undo_meta"]["available"] is True

    viewers = {v["username_lower"]: v for v in client.get("/api/admin/viewers").json()["viewers"]}
    assert viewers["alice"]["chat_points"] == 53
    assert viewers["alice"]["donor_points"] == 102
    assert viewers["bob"]["chat_points"] == 200  # untouched

    # Invalid percent rejected
    assert client.post("/api/admin/viewers/chat-to-donor", json={"percent": 150}).status_code == 400

    # Undo restores Alice to 105/50
    r_undo = client.post("/api/admin/viewers/undo")
    assert r_undo.status_code == 200
    assert r_undo.json()["ok"] is True
    assert r_undo.json()["restored_count"] == 3
    assert "chat-to-donor" in r_undo.json()["label"]
    viewers = {v["username_lower"]: v for v in client.get("/api/admin/viewers").json()["viewers"]}
    assert viewers["alice"]["chat_points"] == 105
    assert viewers["alice"]["donor_points"] == 50

    # Second undo with no snapshot fails with 400
    assert client.post("/api/admin/viewers/undo").status_code == 400

    # Clear chat + undo
    r_cc = client.post("/api/admin/viewers/clear-chat")
    assert r_cc.status_code == 200
    assert r_cc.json()["affected"] == 3
    assert all(v["chat_points"] == 0 for v in client.get("/api/admin/viewers").json()["viewers"])
    assert client.post("/api/admin/viewers/undo").status_code == 200

    # Clear donor + undo
    r_cd = client.post("/api/admin/viewers/clear-donor")
    assert r_cd.status_code == 200
    assert r_cd.json()["affected"] == 2  # Alice & Bob had donor > 0
    assert all(v["donor_points"] == 0 for v in client.get("/api/admin/viewers").json()["viewers"])
    assert client.post("/api/admin/viewers/undo").status_code == 200

    # Export CSV
    r_csv = client.get("/api/admin/viewers/export-csv")
    assert r_csv.status_code == 200
    assert "text/csv" in r_csv.headers["content-type"]
    assert "attachment" in r_csv.headers["content-disposition"]
    rows = list(csv.DictReader(io.StringIO(r_csv.text)))
    assert len(rows) == 3
    assert list(rows[0].keys()) == [
        "platform",
        "username",
        "chat_points",
        "donor_points",
        "last_activity_ts",
        "total_summons",
        "sprint_xp",
    ]

    # Import CSV (merge mode updates existing + adds new; replace mode replaces all)
    now = int(time.time())
    old_ts = now - 10 * 86400
    csv_merge = (
        "platform,username,chat_points,donor_points,last_activity_ts,total_summons,sprint_xp\n"
        f"twitch,OldLow,20,5,{old_ts},1,0\n"
        f"twitch,OldHighChat,500,5,{old_ts},1,0\n"
        f"twitch,RecentLow,10,0,{now},0,0\n"
        f"twitch,OldDonor,10,200,{old_ts},2,10\n"
    )
    r_imp_m = client.post("/api/admin/viewers/import-csv", json={"csv_text": csv_merge, "mode": "merge"})
    assert r_imp_m.status_code == 200
    assert r_imp_m.json()["imported"] == 4
    assert client.get("/api/admin/viewers").json()["count"] == 7

    # Prune inactive >= 5 days, donor < 100, max_chat_only <= 50 -> only OldLow + Carol (last_activity_ts=0, chat=30, donor=0)
    r_prune = client.post(
        "/api/admin/viewers/prune",
        json={"inactive_days": 5, "donor_below": 100, "max_chat_only": 50},
    )
    assert r_prune.status_code == 200
    assert r_prune.json()["removed"] == 2
    remaining = {v["username_lower"] for v in client.get("/api/admin/viewers").json()["viewers"]}
    assert "oldlow" not in remaining
    assert "carol" not in remaining
    assert "oldhighchat" in remaining  # chat_points=500 > 50
    assert "recentlow" in remaining    # recent activity
    assert "olddonor" in remaining     # donor_points=200 >= 100

    # Undo prune restores OldLow & Carol
    assert client.post("/api/admin/viewers/undo").status_code == 200
    assert client.get("/api/admin/viewers").json()["count"] == 7

    # Import CSV replace mode
    csv_rep = (
        "platform,username,chat_points,donor_points,last_activity_ts,total_summons,sprint_xp\n"
        "twitch,OnlyOne,77,88,1000,3,40\n"
    )
    r_imp_r = client.post("/api/admin/viewers/import-csv", json={"csv_text": csv_rep, "mode": "replace"})
    assert r_imp_r.status_code == 200
    assert r_imp_r.json()["imported"] == 1
    all_v = client.get("/api/admin/viewers").json()["viewers"]
    assert len(all_v) == 1 and all_v[0]["username"] == "OnlyOne"

    # Bad CSV returns 400
    assert client.post("/api/admin/viewers/import-csv", json={"csv_text": "foo,bar\n1,2", "mode": "merge"}).status_code == 400

    # CPR convert: channel_points // 20 default, and explicit donor_points override
    r_cpr1 = client.post(
        "/api/admin/viewers/cpr-convert",
        json={"username": "OnlyOne", "channel_points": 500},
    )
    assert r_cpr1.status_code == 200
    assert r_cpr1.json()["donor_added"] == 25
    assert r_cpr1.json()["viewer"]["donor_points"] == 88 + 25

    r_cpr2 = client.post(
        "/api/admin/viewers/cpr-convert",
        json={"username": "NewCPR", "platform": "youtube", "channel_points": 100, "donor_points": 42},
    )
    assert r_cpr2.status_code == 200
    assert r_cpr2.json()["donor_added"] == 42
    assert r_cpr2.json()["viewer"]["platform"] == "youtube"


def test_activity_feed_logging_and_refund(client: TestClient):
    # Seed viewer with 3 chat_points + 20 donor_points -> !spawn rat (cost 5) uses 3 chat + 2 donor!
    _seed_viewer(client, "Spender", platform="twitch", chat_points=3, donor_points=20)
    # Mark first_words already seen so +50 first-words bonus doesn't alter balances
    client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {"platform": "twitch", "username": "Spender", "message": "hello"},
        },
    )
    # Reset back to exact 3 chat, 20 donor
    _seed_viewer(client, "Spender", platform="twitch", chat_points=3, donor_points=20)

    # 1. Successful paid spend
    r_ok = client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {"platform": "twitch", "username": "Spender", "message": "!spawn rat"},
            "mock_game_result": {"success": True, "monster": "rat"},
        },
    )
    assert r_ok.status_code == 200

    # 2. Failed Game WS spend (auto-refunded)
    r_fail = client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {"platform": "twitch", "username": "Spender", "message": "!spawn crab"},
            "mock_game_result": {"success": False, "error": "Hero dead"},
        },
    )
    assert r_fail.status_code == 200

    # 3. Insufficient points failure (scorpio costs 80, Spender has 18)
    client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {"platform": "twitch", "username": "Spender", "message": "!spawn scorpio"},
        },
    )

    # 4. Summon audit entry
    client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {"platform": "twitch", "username": "Spender", "message": "!summon rat"},
        },
    )

    # Check GET /api/admin/activity filtering
    ev_all = client.get("/api/admin/activity?kind=all").json()["events"]
    assert len(ev_all) == 4

    ev_spend = client.get("/api/admin/activity?kind=spend").json()["events"]
    assert len(ev_spend) == 1
    spend_row = ev_spend[0]
    assert spend_row["command"] == "spawn"
    assert spend_row["monster"] == "rat"
    assert spend_row["cost"] == 5
    assert spend_row["chat_used"] == 3
    assert spend_row["donor_used"] == 2
    assert spend_row["refunded"] is False

    ev_summon = client.get("/api/admin/activity?kind=summon").json()["events"]
    assert len(ev_summon) == 1
    assert ev_summon[0]["monster"] == "rat"

    ev_failed = client.get("/api/admin/activity?kind=failed").json()["events"]
    assert len(ev_failed) == 2
    assert all(e["refunded"] is True for e in ev_failed)

    # Search filter works
    ev_search = client.get("/api/admin/activity?kind=all&search=crab").json()["events"]
    assert len(ev_search) == 1
    assert ev_search[0]["monster"] == "crab"

    # Refund the successful spend -> restores +3 chat, +2 donor
    r_ref = client.post(f"/api/admin/activity/{spend_row['id']}/refund")
    assert r_ref.status_code == 200
    ref_body = r_ref.json()
    assert ref_body["ok"] is True
    assert ref_body["refunded_chat"] == 3
    assert ref_body["refunded_donor"] == 2
    assert ref_body["viewer"]["chat_points"] == 3
    assert ref_body["viewer"]["donor_points"] == 20

    # Double-refund rejected with 400
    assert client.post(f"/api/admin/activity/{spend_row['id']}/refund").status_code == 400
    # Auto-refunded failed entry rejected with 400
    assert client.post(f"/api/admin/activity/{ev_failed[0]['id']}/refund").status_code == 400
    # Nonexistent ID returns 404
    assert client.post("/api/admin/activity/999999/refund").status_code == 404


def test_session_lifecycle_and_clear_flag(client: TestClient):
    _seed_viewer(client, "Farder", platform="twitch", chat_points=200, donor_points=0)

    r_start = client.post("/api/admin/session/start")
    assert r_start.status_code == 200
    assert r_start.json()["session"]["stream_started_at"] > 0

    # Trigger !fard -> populates fard_used and first_words
    client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {"platform": "twitch", "username": "Farder", "message": "!fard"},
        },
    )
    sess = client.get("/api/admin/session").json()["session"]
    assert "farder" in sess["fard_used"]
    assert sess["fard_used_count"] == 1
    assert "farder" in sess["first_words"]
    assert sess["first_words_count"] == 1

    # Clear fard_used flag
    r_cf = client.post(
        "/api/admin/session/clear-flag",
        json={"flag": "fard_used", "username": "Farder"},
    )
    assert r_cf.status_code == 200
    assert r_cf.json()["removed"] is True
    assert r_cf.json()["session"]["fard_used_count"] == 0

    # Invalid flag returns 400
    assert client.post("/api/admin/session/clear-flag", json={"flag": "bogus", "username": "Farder"}).status_code == 400

    # Schedule end
    r_sched = client.post("/api/admin/session/schedule-end")
    assert r_sched.status_code == 200
    assert r_sched.json()["session"]["pending_end"] is True
    assert r_sched.json()["session"]["retry_after_sec"] is not None

    # Force end saves undo snapshot & autobanks chat points
    r_end = client.post("/api/admin/session/force-end")
    assert r_end.status_code == 200
    end_body = r_end.json()
    assert end_body["ok"] is True
    assert end_body["result"]["users_affected"] >= 1
    assert end_body["session"]["pending_end"] is False
    assert end_body["viewer_undo_meta"]["available"] is True

    v_after = client.get("/api/admin/viewers?search=farder").json()["viewers"][0]
    assert v_after["chat_points"] == 0
    assert v_after["donor_points"] > 0

    # Undo restores pre-force-end chat balance
    assert client.post("/api/admin/viewers/undo").status_code == 200
    v_restored = client.get("/api/admin/viewers?search=farder").json()["viewers"][0]
    assert v_restored["chat_points"] > 0


def test_bestiary_config_update_and_broadcast(client: TestClient):
    with capture_dispatches() as cap:
        r = client.put(
            "/api/admin/bestiary/config",
            json={
                "summon_exp_multiplier": 1.5,
                "heat_window_sec": 600,
                "soft_floor": {"enabled": False},
                "shatter_event": {"duration_sec": 90},
            },
        )
    assert r.status_code == 200
    body = r.json()
    assert body["ok"] is True
    assert body["config"]["summon_exp_multiplier"] == 1.5
    assert body["config"]["heat_window_sec"] == 600
    assert body["config"]["soft_floor"]["enabled"] is False
    assert body["config"]["soft_floor"]["top_n"] == 3  # preserved by merge
    assert body["config"]["shatter_event"]["duration_sec"] == 90
    assert body["bestiary"]["heat"]["window_sec"] == 600
    assert any(m["type"] == "bestiary_update" for m in cap.companion_messages)


def test_play_along_linked_and_catchup_validate(client: TestClient):
    hub = client.app.state.hub

    # Linked clients empty by default
    r_empty = client.get("/api/admin/play-along/linked")
    assert r_empty.status_code == 200
    assert r_empty.json() == {"ok": True, "clients": []}

    # Reads from snapshot play_along_clients when present
    hub.game_ws.snapshot = {
        "play_along_clients": [{"username": "Player1", "depth": 6}]
    }
    r_live = client.get("/api/admin/play-along/linked")
    assert r_live.status_code == 200
    assert len(r_live.json()["clients"]) == 1
    assert r_live.json()["clients"][0]["username"] == "Player1"

    # Valid catchup bonus items
    r_val_ok = client.post(
        "/api/admin/play-along/catchup/validate",
        json={
            "all_regions_bonus_items": "Rationx5, PotionOfHealing x3",
            "regions": {
                "goo": "PlateArmor+2, ScrollOfUpgrade+0x2",
                "tengu": "Wand of Fireblast +5 x1",
                "dm300": "",
                "king": "Torchx20",
            },
        },
    )
    assert r_val_ok.status_code == 200
    assert r_val_ok.json() == {"ok": True, "errors": [], "parsed_count": 6}

    # Invalid catchup bonus items: +6 cap, x21 cap, x0, empty token, malformed tokens
    r_val_bad = client.post(
        "/api/admin/play-along/catchup/validate",
        json={
            "all_regions_bonus_items": "PlateArmor+6, Rationx21, , BadToken+abc",
            "regions": {
                "goo": "Rationx0, Itemx2+3, Item x-2",
                "tengu": "+3",
                "dm300": "",
                "king": "",
            },
        },
    )
    assert r_val_bad.status_code == 200
    bad = r_val_bad.json()
    assert bad["ok"] is False
    assert bad["parsed_count"] == 0
    assert len(bad["errors"]) == 8


def test_streamer_debug_endpoints(client: TestClient):
    hub = client.app.state.hub

    # Disallowed action rejected with 400
    r_bad_act = client.post("/api/admin/debug/action", json={"action": "drop_database"})
    assert r_bad_act.status_code == 400

    # Disconnected game returns 503 cleanly
    r_disc = client.post("/api/admin/debug/action", json={"action": "streamer_heal_all"})
    assert r_disc.status_code == 503
    assert r_disc.json()["ok"] is False

    # Validation errors on bad params
    assert client.post("/api/admin/debug/give-item", json={"item": ""}).status_code == 400
    assert client.post("/api/admin/debug/set-level", json={"level": 0}).status_code == 400
    assert client.post("/api/admin/debug/goto-floor", json={"depth": 99}).status_code == 400
    assert client.post("/api/admin/debug/apply-buff", json={"buff": ""}).status_code == 400

    # Proxy with mock game_ws.send_command verifies exact wire params + username="Streamer"
    sent: list[tuple[str, dict[str, Any]]] = []

    async def fake_send(cmd: str, params: dict[str, Any] | None = None, **kwargs: Any) -> dict[str, Any]:
        sent.append((cmd, dict(params or {})))
        return {"type": "streamer_debug_result", "success": True, "detail": f"ok:{cmd}"}

    orig = hub.game_ws.send_command
    hub.game_ws.send_command = fake_send  # type: ignore[method-assign]
    try:
        r1 = client.post("/api/admin/debug/action", json={"action": "streamer_catchup_apply_goo"})
        assert r1.status_code == 200 and r1.json()["ok"] is True

        r2 = client.post("/api/admin/debug/search", json={"query": "plate", "limit": 8})
        assert r2.status_code == 200 and r2.json()["ok"] is True

        r3 = client.post("/api/admin/debug/give-item", json={"item": "PlateArmor", "quantity": 2, "level": 5})
        assert r3.status_code == 200 and r3.json()["ok"] is True

        r4 = client.post("/api/admin/debug/set-level", json={"level": 15})
        assert r4.status_code == 200 and r4.json()["ok"] is True

        r5 = client.post("/api/admin/debug/goto-floor", json={"depth": 11})
        assert r5.status_code == 200 and r5.json()["ok"] is True

        r6 = client.post("/api/admin/debug/apply-buff", json={"buff": "Haste", "duration": 30, "is_debuff": False})
        assert r6.status_code == 200 and r6.json()["ok"] is True

        r7 = client.post("/api/admin/debug/apply-buff", json={"buff": "Blindness", "duration": 15, "is_debuff": True})
        assert r7.status_code == 200 and r7.json()["ok"] is True
    finally:
        hub.game_ws.send_command = orig  # type: ignore[method-assign]

    assert sent == [
        ("streamer_catchup_apply_goo", {"username": "Streamer"}),
        ("streamer_search_items", {"username": "Streamer", "query": "plate", "limit": 8}),
        ("streamer_give_item", {"username": "Streamer", "item": "PlateArmor", "quantity": 2, "level": 5}),
        ("streamer_set_hero_level", {"username": "Streamer", "level": 15}),
        ("streamer_goto_floor", {"username": "Streamer", "depth": 11}),
        ("streamer_apply_buff", {"username": "Streamer", "buff": "Haste", "duration": 30.0}),
        ("streamer_apply_debuff", {"username": "Streamer", "debuff": "Blindness", "duration": 15.0}),
    ]
