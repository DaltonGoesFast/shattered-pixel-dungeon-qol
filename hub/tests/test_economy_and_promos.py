"""Tests for EconomyService, PromoService, HeroNameService, and spawn pricing math."""
from __future__ import annotations

import pytest

from hub.app.db import DEFAULT_ECONOMY_CONFIG
from hub.app.event_bus import capture_dispatches
from hub.app.runtime import HubRuntime
from hub.app.services.economy import compute_spawn_cost


def test_spawn_cost_depth_scaling():
    cfg = DEFAULT_ECONOMY_CONFIG
    # Rat native=1 (base=5): at depth 1 -> 5; deeper (depth 4) -> 5 // 2 = 2
    assert compute_spawn_cost("rat", cfg, depth=1) == 5
    assert compute_spawn_cost("rat", cfg, depth=4) == 2

    # Skeleton native=6 (prison, base=20): from sewers (depth=2) -> tier 2 (+20%) => 24
    assert compute_spawn_cost("skeleton", cfg, depth=2) == 24
    assert compute_spawn_cost("skeleton", cfg, depth=6) == 20
    assert compute_spawn_cost("skeleton", cfg, depth=10) == 10

    # Scorpio native=23 (halls, base=80): from sewers (depth=1) -> tier 3 (+40%) => 112
    assert compute_spawn_cost("scorpio", cfg, depth=1) == 112
    # From caves (depth=12) -> tier 2 (+20%) => 96
    assert compute_spawn_cost("scorpio", cfg, depth=12) == 96


@pytest.mark.asyncio
async def test_fard_once_per_stream_and_double_points(hub_runtime: HubRuntime):
    with capture_dispatches() as cap:
        res1 = await hub_runtime.economy.handle_chat_message(
            {"platform": "twitch", "username": "Alice", "message": "!fard", "is_subscriber": True}
        )
    assert res1["ok"] is True
    assert res1["extend_minutes"] == 6
    assert await hub_runtime.promos.is_double_points_active() is True
    assert any(m["type"] == "play_sfx" and m["payload"]["sound_id"] == "fard" for m in cap.companion_messages)
    assert any(m["type"] == "counters_update" and m["payload"]["total_fard"] == 1 for m in cap.companion_messages)

    # Second !fard in same stream is skipped
    res2 = await hub_runtime.economy.handle_chat_message(
        {"platform": "twitch", "username": "Alice", "message": "!fard"}
    )
    assert res2.get("skipped") == "already_used"


@pytest.mark.asyncio
async def test_spend_reserve_and_refund_on_game_failure(hub_runtime: HubRuntime):
    await hub_runtime.db.upsert_viewer(
        {"platform": "twitch", "username_lower": "bob", "username": "Bob", "chat_points": 50, "donor_points": 100}
    )
    # Mark first_words already seen so bonus doesn't alter balance
    sess = await hub_runtime.economy._load_session()
    sess["first_words"]["bob"] = True
    await hub_runtime.economy._save_session(sess)

    # Failure when game disconnected -> full refund
    with capture_dispatches(mock_game_result={"success": False, "error": "Hero dead"}) as cap:
        res = await hub_runtime.economy.handle_chat_message(
            {"platform": "twitch", "username": "Bob", "message": "!spawn rat"}
        )
    assert res["ok"] is False
    v_after_fail = await hub_runtime.db.get_viewer("twitch", "Bob")
    assert v_after_fail["chat_points"] == 50
    assert v_after_fail["donor_points"] == 100
    assert any(m["type"] == "command_result" and m["payload"]["success"] is False for m in cap.companion_messages)

    # Success with mock game result -> deducts 5 chat pts and broadcasts command_pending + command_result
    with capture_dispatches(mock_game_result={"success": True, "monster": "rat"}) as cap2:
        res_ok = await hub_runtime.economy.handle_chat_message(
            {"platform": "twitch", "username": "Bob", "message": "!spawn rat"}
        )
    assert res_ok["ok"] is True
    v_after_ok = await hub_runtime.db.get_viewer("twitch", "Bob")
    assert v_after_ok["chat_points"] == 45
    assert any(m["type"] == "command_pending" for m in cap2.companion_messages)
    assert any(m["type"] == "command_result" and m["payload"]["success"] is True for m in cap2.companion_messages)
    assert any(m["type"] == "chat_reply" for m in cap2.streamerbot_messages)


@pytest.mark.asyncio
async def test_free_promo_and_spend_disabled(hub_runtime: HubRuntime):
    await hub_runtime.db.upsert_viewer(
        {"platform": "twitch", "username_lower": "poor", "username": "Poor", "chat_points": 0, "donor_points": 0}
    )
    sess = await hub_runtime.economy._load_session()
    sess["first_words"]["poor"] = True
    await hub_runtime.economy._save_session(sess)

    await hub_runtime.promos.activate_free_promo("cost_per_monster.rat", minutes=5)
    with capture_dispatches(mock_game_result={"success": True, "monster": "rat"}):
        res = await hub_runtime.economy.handle_chat_message(
            {"platform": "twitch", "username": "Poor", "message": "!spawn rat"}
        )
    assert res["ok"] is True
    assert res["result"]["is_free"] is True

    # Disable spending -> blocked
    await hub_runtime.promos.set_spend_enabled(False)
    res_blocked = await hub_runtime.economy.handle_chat_message(
        {"platform": "twitch", "username": "Poor", "message": "!spawn rat"}
    )
    assert res_blocked["ok"] is False
    assert res_blocked["error"] == "spend_disabled"


@pytest.mark.asyncio
async def test_bank_givepoints_info_and_hero_name(hub_runtime: HubRuntime):
    await hub_runtime.db.upsert_viewer(
        {"platform": "twitch", "username_lower": "carol", "username": "Carol", "chat_points": 200, "donor_points": 0}
    )
    sess = await hub_runtime.economy._load_session()
    sess["first_words"]["carol"] = True
    await hub_runtime.economy._save_session(sess)

    # Bank 100 chat pts at 10% -> +10 donor pts
    res_bank = await hub_runtime.economy.handle_chat_message(
        {"platform": "twitch", "username": "Carol", "message": "!bank 100"}
    )
    assert res_bank["ok"] is True
    assert res_bank["donor_gain"] == 10
    v = await hub_runtime.db.get_viewer("twitch", "Carol")
    assert v["chat_points"] == 100
    assert v["donor_points"] == 10

    # Givepoints
    res_give = await hub_runtime.economy.handle_chat_message(
        {"platform": "twitch", "username": "Carol", "message": "!givepoints 40 Dave"}
    )
    assert res_give["ok"] is True
    vd = await hub_runtime.db.get_viewer("twitch", "Dave")
    assert vd["chat_points"] == 40

    # Stream info commands (!seed, !challenge, !mimic)
    hub_runtime.game_ws.snapshot = {
        "seed": "AAA-BBB-CCC",
        "challenges": ["On Diet", "Faith is My Armor"],
        "equipped": {"misc": {"name": "MimicTooth"}},
    }
    r_seed = await hub_runtime.economy.handle_chat_message(
        {"platform": "youtube", "username": "Carol", "message": "!seed"}
    )
    assert "AAA-BBB-CCC" in r_seed["reply"]
    r_mimic = await hub_runtime.economy.handle_chat_message(
        {"platform": "youtube", "username": "Carol", "message": "!mimic"}
    )
    assert r_mimic["has_mimic_tooth"] is True

    # Hero name blocklist & poll
    await hub_runtime.hero_name.set_blocklist(["badword"])
    ok_bad, reason = await hub_runtime.hero_name.submit_name("u1", "badword99")
    assert ok_bad is False and reason == "blocklist"
    for i in range(4):
        ok_good, _ = await hub_runtime.hero_name.submit_name(f"user{i}", f"Hero{i}")
        assert ok_good is True
    ok_p, poll = await hub_runtime.hero_name.start_poll(4)
    assert ok_p is True and len(poll["options"]) == 4
    await hub_runtime.hero_name.record_vote("voter1", 2)
    ok_f, fin = await hub_runtime.hero_name.finalize_poll()
    assert ok_f is True and fin["winner"] == poll["options"][1]["name"]


@pytest.mark.asyncio
async def test_first_words_decoupled_welcome_for_youtube_ordering(hub_runtime: HubRuntime):
    cfg = await hub_runtime.db.get_economy_config()
    fw_base = int(cfg.get("first_words_bonus", 50) or 0)
    msg_base = int(cfg.get("points_per_message", 5) or 0)

    # 1. YouTubeMessage arrives first with is_first_words=False
    with capture_dispatches() as cap1:
        await hub_runtime.economy.handle_chat_message(
            {"platform": "youtube", "username": "YtViewer", "message": "hello!", "is_first_words": False}
        )
    v1 = await hub_runtime.db.get_viewer("youtube", "YtViewer")
    assert v1["chat_points"] == fw_base + msg_base
    assert not any(m["type"] == "welcome_toast" for m in cap1.companion_messages)
    assert not any(
        m["type"] == "play_sfx" and m["payload"]["sound_id"] == "welcome"
        for m in cap1.companion_messages
    )

    # 2. YouTubeFirstWords arrives ~25ms later with is_first_words=True
    with capture_dispatches() as cap2:
        await hub_runtime.economy.handle_chat_message(
            {"platform": "youtube", "username": "YtViewer", "message": "hello!", "is_first_words": True}
        )
    v2 = await hub_runtime.db.get_viewer("youtube", "YtViewer")
    # Bonus NOT awarded a second time (cooldown blocks passive message earn too)
    assert v2["chat_points"] == fw_base + msg_base
    toasts2 = [m for m in cap2.companion_messages if m["type"] == "welcome_toast"]
    sfx2 = [
        m for m in cap2.companion_messages
        if m["type"] == "play_sfx" and m["payload"]["sound_id"] == "welcome"
    ]
    assert len(toasts2) == 1
    assert toasts2[0]["payload"]["kind"] == "first_words"
    assert toasts2[0]["payload"]["platform"] == "youtube"
    assert toasts2[0]["payload"]["username"] == "YtViewer"
    assert toasts2[0]["payload"]["ttl_sec"] == 7.0
    assert len(sfx2) == 1

    # 3. Subsequent is_first_words=True does NOT duplicate toast/SFX or bonus
    with capture_dispatches() as cap3:
        await hub_runtime.economy.handle_chat_message(
            {"platform": "youtube", "username": "YtViewer", "message": "again!", "is_first_words": True}
        )
    v3 = await hub_runtime.db.get_viewer("youtube", "YtViewer")
    assert v3["chat_points"] == fw_base + msg_base
    assert not any(m["type"] == "welcome_toast" for m in cap3.companion_messages)
    assert not any(
        m["type"] == "play_sfx" and m["payload"]["sound_id"] == "welcome"
        for m in cap3.companion_messages
    )

    # 4. clear_session_flag("first_words", ...) clears both buckets so both fire again
    removed, _ = await hub_runtime.economy.clear_session_flag("first_words", "@ytviewer")
    assert removed is True
    sess = await hub_runtime.economy._load_session()
    assert "ytviewer" not in sess.get("first_words", {})
    assert "ytviewer" not in sess.get("first_words_welcomed", {})

    with capture_dispatches() as cap4:
        await hub_runtime.economy.handle_chat_message(
            {"platform": "youtube", "username": "YtViewer", "message": "back!", "is_first_words": True}
        )
    v4 = await hub_runtime.db.get_viewer("youtube", "YtViewer")
    assert v4["chat_points"] == (fw_base * 2) + msg_base
    assert len([m for m in cap4.companion_messages if m["type"] == "welcome_toast"]) == 1
    assert len([
        m for m in cap4.companion_messages
        if m["type"] == "play_sfx" and m["payload"]["sound_id"] == "welcome"
    ]) == 1
