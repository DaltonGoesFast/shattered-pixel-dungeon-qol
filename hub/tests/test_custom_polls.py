"""Tests for general-purpose cross-platform (Twitch + YouTube) custom polls and Admin API."""
from __future__ import annotations

import pytest
from fastapi.testclient import TestClient

from hub.app.event_bus import capture_dispatches
from hub.app.runtime import HubRuntime


@pytest.mark.asyncio
async def test_custom_poll_validation_and_limits(hub_runtime: HubRuntime):
    # Empty title rejected
    ok, data = await hub_runtime.polls.start_poll(title="  ", options=["A", "B"])
    assert ok is False
    assert "title" in data["error"].lower()

    # Fewer than 2 options rejected
    ok, data = await hub_runtime.polls.start_poll(title="Pick class", options=["Warrior"])
    assert ok is False
    assert "2" in data["error"]

    # Duplicate options (case-insensitive) rejected
    ok, data = await hub_runtime.polls.start_poll(title="Pick class", options=["Warrior", "warrior"])
    assert ok is False
    assert "duplicate" in data["error"].lower()

    # Twitch title > 60 chars rejected when Twitch is included
    ok, data = await hub_runtime.polls.start_poll(
        title="X" * 61,
        options=["A", "B"],
        platforms=["twitch", "youtube"],
    )
    assert ok is False
    assert "60" in data["error"]

    # Twitch option > 25 chars rejected when Twitch is included
    ok, data = await hub_runtime.polls.start_poll(
        title="Pick one",
        options=["A" * 26, "B"],
        platforms=["twitch", "youtube"],
    )
    assert ok is False
    assert "25" in data["error"]

    # More than 4 options rejected when YouTube is included
    ok, data = await hub_runtime.polls.start_poll(
        title="Pick class",
        options=["Warrior", "Mage", "Rogue", "Huntress", "Duelist"],
        platforms=["twitch", "youtube"],
    )
    assert ok is False
    assert "4" in data["error"]

    # 5 options allowed when Twitch-only, and duration clamped to [15, 1800]
    with capture_dispatches() as cap:
        ok, poll = await hub_runtime.polls.start_poll(
            title="Pick class",
            options=["Warrior", "Mage", "Rogue", "Huntress", "Duelist"],
            duration_sec=5,
            platforms=["twitch"],
        )
    assert ok is True
    assert poll["duration_sec"] == 15
    assert len(poll["options"]) == 5
    create_msgs = [m for m in cap.streamerbot_messages if m["type"] == "poll_create"]
    assert len(create_msgs) == 1
    assert len(create_msgs[0]["payload"]["options"]) == 5
    assert create_msgs[0]["payload"]["platforms"] == ["twitch"]


@pytest.mark.asyncio
async def test_custom_poll_combined_twitch_youtube_auto_finalize_and_announce(hub_runtime: HubRuntime):
    with capture_dispatches() as cap_start:
        ok, poll = await hub_runtime.polls.start_poll(
            title="Next challenge?",
            options=["Warrior", "Mage", "Rogue"],
            duration_sec=120,
            platforms=["twitch", "youtube"],
            announce_winner=True,
        )
    assert ok is True
    poll_id = poll["poll_id"]
    assert poll_id.startswith("cpoll-")
    create_msgs = [m for m in cap_start.streamerbot_messages if m["type"] == "poll_create"]
    assert len(create_msgs) == 1
    assert create_msgs[0]["payload"]["duration_sec"] == 120

    # Both platforms confirm creation
    await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_status",
            "payload": {
                "poll_id": poll_id,
                "platform": "twitch",
                "status": "created",
                "platform_poll_id": "tw-poll-101",
                "title": "Next challenge?",
            },
        }
    )
    await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_status",
            "payload": {
                "poll_id": poll_id,
                "platform": "youtube",
                "status": "created",
                "title": "Next challenge?",
            },
        }
    )

    # Live progress update from Twitch (no poll_id echoed — matches by title)
    upd = await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_update",
            "payload": {
                "platform": "twitch",
                "platform_poll_id": "tw-poll-101",
                "title": "Next challenge?",
                "choices": [
                    {"text": "Warrior", "votes": 10},
                    {"text": "Mage", "votes": 4},
                    {"text": "Rogue", "votes": 2},
                ],
                "total_votes": 16,
            },
        }
    )
    assert upd["ok"] is True
    assert upd["total_votes"] == 16

    # Twitch completes first (Warrior leads on Twitch: 10 vs 4)
    res_tw = await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_result",
            "payload": {
                "platform": "twitch",
                "platform_poll_id": "tw-poll-101",
                "title": "Next challenge?",
                "status": "completed",
                "choices": [
                    {"text": "Warrior", "votes": 10},
                    {"text": "Mage", "votes": 4},
                    {"text": "Rogue", "votes": 2},
                ],
                "total_votes": 16,
            },
        }
    )
    assert res_tw["finalized"] is False

    # YouTube completes second (Mage wins combined: 4+15=19 vs Warrior 10+2=12)
    with capture_dispatches() as cap_fin:
        res_yt = await hub_runtime.streamerbot_ws.handle_inbound(
            {
                "v": 2,
                "type": "poll_result",
                "payload": {
                    "platform": "youtube",
                    "title": "Next challenge?",
                    "status": "completed",
                    "choices": [
                        {"text": "Warrior", "votes": 2},
                        {"text": "Mage", "votes": 15},
                        {"text": "Rogue", "votes": 1},
                    ],
                    "total_votes": 18,
                },
            }
        )
    assert res_yt["finalized"] is True
    result = res_yt["result"]
    assert result["winner"] == "Mage"
    assert result["is_tie"] is False
    assert result["top_votes"] == 19
    assert result["total_votes"] == 34
    assert result["announced"] is True

    chat_msgs = [m for m in cap_fin.streamerbot_messages if m["type"] == "chat_reply"]
    assert len(chat_msgs) == 1
    assert chat_msgs[0]["payload"]["platform"] == "both"
    assert "Mage" in chat_msgs[0]["payload"]["text"]
    assert "19/34" in chat_msgs[0]["payload"]["text"]

    # State is now idle with last_result populated
    st = await hub_runtime.polls.get_state()
    assert st["poll_active"] is False
    assert st["poll"] is None
    assert st["last_result"]["winner"] == "Mage"


@pytest.mark.asyncio
async def test_custom_poll_early_end_terminates_native_and_handles_tie_or_silent(hub_runtime: HubRuntime):
    ok, poll = await hub_runtime.polls.start_poll(
        title="Tie test",
        options=["Left", "Right"],
        duration_sec=300,
        platforms=["twitch", "youtube"],
        announce_winner=True,
    )
    assert ok is True
    poll_id = poll["poll_id"]

    await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_status",
            "payload": {
                "poll_id": poll_id,
                "platform": "twitch",
                "status": "created",
                "platform_poll_id": "tw-poll-555",
            },
        }
    )
    await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_update",
            "payload": {
                "poll_id": poll_id,
                "platform": "twitch",
                "choices": [{"text": "Left", "votes": 5}, {"text": "Right", "votes": 5}],
                "total_votes": 10,
            },
        }
    )

    with capture_dispatches() as cap_end:
        ok_end, res = await hub_runtime.polls.finalize_poll(end_native=True, reason="admin")
    assert ok_end is True
    assert res["is_tie"] is True
    assert res["winners"] == ["Left", "Right"]
    assert "Tie" in res["announcement_text"]

    end_msgs = [m for m in cap_end.streamerbot_messages if m["type"] == "poll_end"]
    assert len(end_msgs) == 1
    assert end_msgs[0]["payload"]["twitch_poll_id"] == "tw-poll-555"
    assert set(end_msgs[0]["payload"]["platforms"]) == {"twitch", "youtube"}

    chat_msgs = [m for m in cap_end.streamerbot_messages if m["type"] == "chat_reply"]
    assert len(chat_msgs) == 1
    assert "Left & Right" in chat_msgs[0]["payload"]["text"]

    # Silent end (announce_winner=False) sends no chat_reply
    ok2, _ = await hub_runtime.polls.start_poll(
        title="Silent test",
        options=["Yes", "No"],
        announce_winner=False,
    )
    assert ok2 is True
    with capture_dispatches() as cap_silent:
        ok_end2, res2 = await hub_runtime.polls.finalize_poll(end_native=True, reason="admin")
    assert ok_end2 is True
    assert res2["announced"] is False
    assert not any(m["type"] == "chat_reply" for m in cap_silent.streamerbot_messages)


@pytest.mark.asyncio
async def test_custom_poll_blocks_while_hero_name_poll_active(hub_runtime: HubRuntime):
    for user, name in [("a", "Bob"), ("b", "Gooey"), ("c", "Rat"), ("d", "Crab")]:
        await hub_runtime.hero_name.submit_name(user, name)
    ok_hero, _ = await hub_runtime.hero_name.start_poll(4, trigger="admin")
    assert ok_hero is True

    ok_custom, data = await hub_runtime.polls.start_poll(
        title="Side poll",
        options=["One", "Two"],
    )
    assert ok_custom is False
    assert "Hero Name poll" in data["error"]


def test_admin_custom_poll_rest_endpoints(client: TestClient):
    # Initial state
    r0 = client.get("/api/admin/polls")
    assert r0.status_code == 200
    assert r0.json()["poll_active"] is False

    # Also included in /api/admin/state
    rs = client.get("/api/admin/state")
    assert rs.status_code == 200
    assert "custom_poll" in rs.json()

    # Invalid start returns 400
    r_bad = client.post(
        "/api/admin/polls/start",
        json={"title": "Bad", "options": ["Only one"]},
    )
    assert r_bad.status_code == 400
    assert r_bad.json()["ok"] is False

    # Valid start returns 200
    r_start = client.post(
        "/api/admin/polls/start",
        json={
            "title": "Boss strat?",
            "options": ["Fight", "Run"],
            "duration_sec": 90,
            "platforms": ["twitch", "youtube"],
            "announce_winner": True,
        },
    )
    assert r_start.status_code == 200
    body = r_start.json()
    assert body["ok"] is True
    assert body["data"]["title"] == "Boss strat?"
    assert body["data"]["duration_sec"] == 90

    # End poll returns 200
    r_end = client.post("/api/admin/polls/end", json={"announce_winner": False})
    assert r_end.status_code == 200
    end_body = r_end.json()
    assert end_body["ok"] is True
    assert end_body["data"]["announced"] is False
    assert end_body["data"]["total_votes"] == 0

    # Ending again returns 400
    r_end2 = client.post("/api/admin/polls/end", json={})
    assert r_end2.status_code == 400
