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
