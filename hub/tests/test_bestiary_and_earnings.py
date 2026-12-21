"""Tests for Bestiary progression (XP, pips, shatter, level-up, crowns) and Earnings ledger."""
from __future__ import annotations

import pytest

from hub.app.event_bus import capture_dispatches
from hub.app.runtime import HubRuntime


@pytest.mark.asyncio
async def test_bestiary_summon_shatter_and_level_up(hub_runtime: HubRuntime):
    # Tune low threshold for deterministic level-up & pip testing
    bcfg = await hub_runtime.bestiary.get_config()
    bcfg["levels"][0]["bar_threshold"] = 20
    bcfg["levels"][0]["pip_count"] = 2
    bcfg["per_user_bar_cap_fraction"] = 0.0
    await hub_runtime.db.set_economy_value("bestiary_config", bcfg)

    with capture_dispatches() as cap:
        r1 = await hub_runtime.bestiary.apply_summon("Alice", "crab", platform="twitch")
    assert r1["ok"] is True
    assert r1["xp"] >= 3
    assert any(m["type"] == "summon_march" for m in cap.companion_messages)
    assert any(m["type"] == "play_sfx" and m["payload"]["sound_id"] == "summon" for m in cap.companion_messages)

    # Push across pip & level-up threshold (albino costs 50 -> 10 XP)
    with capture_dispatches() as cap2:
        await hub_runtime.bestiary.apply_summon("Alice", "albino", platform="twitch")
        r3 = await hub_runtime.bestiary.apply_summon("Alice", "albino", platform="twitch")

    assert r3["leveled_up"] is True
    assert r3["level"] == 2
    assert len(r3["shatter_events"]) >= 1
    assert any(m["type"] == "play_sfx" and m["payload"]["sound_id"] == "level_up" for m in cap2.companion_messages)
    assert any(m["type"] == "play_sfx" and m["payload"]["sound_id"] == "shatter" for m in cap2.companion_messages)

    # Alice received Level 1 sprint donor purse (100 donor pts) and is in Hall of Fame
    v_alice = await hub_runtime.db.get_viewer("twitch", "Alice")
    assert v_alice["donor_points"] == 100
    hud = await hub_runtime.bestiary.get_hud_payload()
    assert len(hud["hall_of_fame"]) == 1
    assert hud["hall_of_fame"][0]["user"] == "Alice"


@pytest.mark.asyncio
async def test_earnings_donation_idempotency_and_donor_points(hub_runtime: HubRuntime):
    # Enable 2x points so Alice gets 2x on donor points (10 pts/cent * 500 cents * 2 = 10000)
    await hub_runtime.promos.start_double_points(10)

    with capture_dispatches() as cap:
        res1 = await hub_runtime.earnings.record_donation(
            platform="youtube",
            kind="superchat",
            username="Alice",
            amount_cents=500,
            message="Good luck!",
            event_id="yt-sc-1001",
        )
    assert res1["ok"] is True
    assert res1["duplicate"] is False
    assert res1["donor_points_awarded"] == 10000
    assert any(m["type"] == "paid_notice" for m in cap.companion_messages)
    assert any(m["type"] == "earnings_update" for m in cap.companion_messages)
    assert any(m["type"] == "tts_speak" and "Alice" in m["payload"]["text"] for m in cap.streamerbot_messages)

    # Duplicate event_id within 60s MUST be ignored
    res_dup = await hub_runtime.earnings.record_donation(
        platform="youtube",
        kind="superchat",
        username="Alice",
        amount_cents=500,
        message="Good luck!",
        event_id="yt-sc-1001",
    )
    assert res_dup["duplicate"] is True

    snap = await hub_runtime.earnings.get_snapshot()
    assert snap["total_cents"] == 500
    assert snap["youtube_cents"] == 500
    assert snap["donors"][0]["username"] == "Alice"


@pytest.mark.asyncio
async def test_earnings_youtube_jewels_and_supersticker(hub_runtime: HubRuntime):
    with capture_dispatches() as cap:
        res = await hub_runtime.earnings.record_donation(
            platform="youtube",
            kind="youtube_jewels",
            username="JewelFan",
            amount_cents=50,
            gift_name="Thumbs up",
            count=2,
            event_id="yt-jewels-1001",
        )
    assert res["ok"] is True
    assert res["duplicate"] is False
    assert res["amount_cents"] == 50
    assert res["donor_points_awarded"] == 500  # 10 pts/cent * 50 cents * 1x
    assert res["tts_text"] == "JewelFan sent a YouTube gift (2 Thumbs up)!"

    snap = await hub_runtime.earnings.get_snapshot()
    assert snap["total_cents"] == 50
    assert snap["youtube_cents"] == 50
    assert snap["donors"][0]["username"] == "JewelFan"

    viewer = await hub_runtime.db.get_viewer("youtube", "JewelFan")
    assert viewer["donor_points"] == 500

    assert any(
        m["type"] == "paid_notice"
        and m["payload"]["kind"] == "youtube_jewels"
        and m["payload"]["platform"] == "youtube"
        and m["payload"]["gift_name"] == "Thumbs up"
        and m["payload"]["count"] == 2
        for m in cap.companion_messages
    )
    assert any(
        m["type"] == "play_sfx" and m["payload"]["sound_id"] == "paid_notice"
        for m in cap.companion_messages
    )
    assert any(
        m["type"] == "tts_speak"
        and m["payload"]["text"] == "JewelFan sent a YouTube gift (2 Thumbs up)!"
        for m in cap.streamerbot_messages
    )

    sticker_tts = hub_runtime.earnings._build_tts_text(
        donor="StickerFan",
        kind="supersticker",
        amount_display="$2.00",
        count=1,
        months=0,
        gift_name="",
        message="",
    )
    assert sticker_tts == "StickerFan sent a $2.00 Super Sticker!"


def test_earnings_set_progress_delete_and_simulator_dry_run(client):
    # 1. Simulated test donations (YT Superchat + TikTok Gift) must NOT add to real earnings
    r_sim_yt = client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "donation_event",
            "payload": {
                "platform": "youtube",
                "kind": "superchat",
                "username": "TestAlice",
                "amount_cents": 500,
                "message": "Testing alerts!",
                "event_id": "sim-sc-test-1",
            },
        },
    )
    assert r_sim_yt.status_code == 200
    sim_yt_body = r_sim_yt.json()
    assert sim_yt_body["ok"] is True
    assert sim_yt_body["result"]["is_test"] is True
    assert sim_yt_body["result"]["donor_points_awarded"] == 0
    assert any(m["type"] == "paid_notice" for m in sim_yt_body["dispatched"]["companion_messages"])
    assert not any(m["type"] == "earnings_update" for m in sim_yt_body["dispatched"]["companion_messages"])

    r_sim_tt = client.post(
        "/api/debug/simulate",
        json={
            "source": "tiktok",
            "event_type": "gift",
            "payload": {
                "username": "TestGiftHero",
                "gift_name": "Rose",
                "diamond_count": 100,
                "repeat_count": 2,
                "event_id": "sim-tt-test-1",
            },
        },
    )
    assert r_sim_tt.status_code == 200
    assert r_sim_tt.json()["result"]["is_test"] is True

    earn_empty = client.get("/api/admin/earnings").json()
    assert earn_empty["earnings"]["total_cents"] == 0
    assert earn_empty["events"] == []

    # 2. Add two real manual donations, then set goal progress for ad revenue without adding a donor
    r_m1 = client.post(
        "/api/admin/earnings/manual",
        json={"username": "RealDonor", "platform": "youtube", "amount_cents": 1000},
    )
    assert r_m1.status_code == 200
    r_m2 = client.post(
        "/api/admin/earnings/manual",
        json={"username": "BogusEntry", "platform": "twitch", "amount_cents": 500},
    )
    assert r_m2.status_code == 200

    # Set total progress to $50.00 (recorded = $15.00 -> adjustment = $35.00)
    r_prog = client.put("/api/admin/earnings/progress", json={"total_cents": 5000})
    assert r_prog.status_code == 200
    prog_data = r_prog.json()
    assert prog_data["earnings"]["total_cents"] == 5000
    assert prog_data["earnings"]["manual_cents"] == 3500
    # Adjustment must NOT appear in Top Donors
    donor_names = [d["username"] for d in prog_data["earnings"]["donors"]]
    assert donor_names == ["RealDonor", "BogusEntry"]

    # Update progress again to $40.00 -> replaces prior adjustment ($25.00, does not stack)
    r_prog2 = client.put("/api/admin/earnings/progress", json={"total_cents": 4000})
    assert r_prog2.status_code == 200
    assert r_prog2.json()["earnings"]["total_cents"] == 4000
    assert r_prog2.json()["earnings"]["manual_cents"] == 2500

    # Setting progress below recorded donations ($15.00) returns 400
    r_low = client.put("/api/admin/earnings/progress", json={"total_cents": 1000})
    assert r_low.status_code == 400
    assert r_low.json()["ok"] is False

    # 3. Delete the individual BogusEntry donation ($5.00)
    events = client.get("/api/admin/earnings").json()["events"]
    bogus_row = next(ev for ev in events if ev["donor_name"] == "BogusEntry")
    r_del = client.delete(f"/api/admin/earnings/events/{bogus_row['id']}")
    assert r_del.status_code == 200
    del_data = r_del.json()
    assert del_data["ok"] is True
    assert del_data["earnings"]["total_cents"] == 3500  # $10 RealDonor + $25 adjustment
    assert [d["username"] for d in del_data["earnings"]["donors"]] == ["RealDonor"]

    # Deleting a missing ID returns 404
    assert client.delete("/api/admin/earnings/events/999999").status_code == 404

    # Setting progress back to exact recorded donations ($10.00) removes the adjustment row
    r_zero_adj = client.put("/api/admin/earnings/progress", json={"total_cents": 1000})
    assert r_zero_adj.status_code == 200
    assert r_zero_adj.json()["earnings"]["manual_cents"] == 0
    assert all(ev["kind"] != "manual_adjustment" for ev in r_zero_adj.json()["events"])
