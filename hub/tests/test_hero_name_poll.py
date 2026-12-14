"""Tests for native Twitch + YouTube Hero Name Poll orchestration, triggers, and Streamer.bot wire contract."""
from __future__ import annotations

import asyncio
from typing import Any

import pytest
from fastapi.testclient import TestClient

from hub.app.event_bus import capture_dispatches
from hub.app.runtime import HubRuntime
from hub.app.services.hero_name import HeroNameService


async def _seed_pot(hub: HubRuntime, names: list[tuple[str, str]] | None = None) -> None:
    entries = names or [
        ("alice", "Sir Bonk"),
        ("bob", "Gooey"),
        ("carol", "PixelBob"),
        ("dave", "RatKing"),
    ]
    for user, hero_name in entries:
        ok, _ = await hub.hero_name.submit_name(user, hero_name)
        assert ok is True


@pytest.mark.asyncio
async def test_goo_kill_auto_starts_native_poll_and_resets_after_hero_death(hub_runtime: HubRuntime):
    # Not enough names yet -> boss_slain skips cleanly WITHOUT permanently burning hero_name_goo_polled
    await hub_runtime.hero_name.submit_name("alice", "Sir Bonk")
    with capture_dispatches() as cap_skip:
        res_skip = await hub_runtime.economy.handle_game_event("boss_slain", {"depth": 5})
    assert res_skip["ok"] is True
    assert res_skip["poll_started"] is None
    assert "Need at least 4" in (res_skip["poll_error"] or "")
    assert not any(m["type"] == "poll_create" for m in cap_skip.streamerbot_messages)

    # Seed remaining 3 names -> Goo kill (depth 5, matching Java mod payload) starts native Twitch+YouTube poll
    await _seed_pot(hub_runtime)
    with capture_dispatches() as cap_start:
        res_go = await hub_runtime.economy.handle_game_event("boss_slain", {"depth": 5})
    assert res_go["ok"] is True
    assert res_go["poll_started"] is not None
    poll_id = res_go["poll_started"]["poll_id"]
    poll_msgs = [m for m in cap_start.streamerbot_messages if m["type"] == "poll_create"]
    assert len(poll_msgs) == 1
    p_payload = poll_msgs[0]["payload"]
    assert p_payload["poll_id"] == poll_id
    assert p_payload["title"] == "Name the hero"
    assert len(p_payload["options"]) == 4
    assert p_payload["platforms"] == ["twitch", "youtube"]
    assert p_payload["duration_sec"] == 60

    # Duplicate Goo boss_slain in same run does NOT start a second poll
    with capture_dispatches() as cap_dup:
        res_dup = await hub_runtime.economy.handle_game_event("boss_slain", {"boss": "goo", "depth": 5})
    assert res_dup["poll_started"] is None
    assert not any(m["type"] == "poll_create" for m in cap_dup.streamerbot_messages)

    # Finalize current poll, add 1 fresh submitter (replacing winner), hero dies -> next Goo kill triggers again!
    await hub_runtime.hero_name.finalize_poll(end_native=False)
    await hub_runtime.hero_name.submit_name("erin", "NewHero")
    await hub_runtime.economy.handle_game_event("hero_died", {"nine_challenge": False})
    with capture_dispatches() as cap_next:
        res_next = await hub_runtime.economy.handle_game_event("boss_slain", {"depth": 5})
    assert res_next["poll_started"] is not None
    assert res_next["poll_started"]["poll_id"] != poll_id
    assert any(m["type"] == "poll_create" for m in cap_next.streamerbot_messages)


@pytest.mark.asyncio
async def test_combined_twitch_and_youtube_votes_auto_finalize_and_apply_in_game(hub_runtime: HubRuntime):
    await _seed_pot(hub_runtime)

    with capture_dispatches() as cap_start:
        ok, poll = await hub_runtime.hero_name.start_poll(4, trigger="goo_kill")
    assert ok is True
    poll_id = poll["poll_id"]
    opt_names = [o["name"] for o in poll["options"]]
    assert any(m["type"] == "poll_create" for m in cap_start.streamerbot_messages)

    # Both platforms confirm poll creation
    s_tw = await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_status",
            "payload": {
                "poll_id": poll_id,
                "platform": "twitch",
                "status": "created",
                "platform_poll_id": "tw-123",
                "title": "Name the hero",
            },
        }
    )
    s_yt = await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_status",
            "payload": {
                "poll_id": poll_id,
                "platform": "youtube",
                "status": "created",
                "title": "Name the hero",
            },
        }
    )
    assert s_tw["finalized"] is False and s_yt["finalized"] is False

    # Unrelated Twitch poll must be ignored cleanly
    ignored = await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_result",
            "payload": {
                "platform": "twitch",
                "title": "Which class next?",
                "status": "completed",
                "choices": [{"text": "Warrior", "votes": 99}, {"text": "Mage", "votes": 10}],
            },
        }
    )
    assert ignored.get("ignored") is True
    assert ignored.get("reason") == "title_mismatch"

    # Live progress poll_update from Twitch (should be overwritten, NOT double-counted by poll_result)
    await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_update",
            "payload": {
                "platform": "twitch",
                "title": "Name the hero",
                "total_votes": 5,
                "choices": [
                    {"text": opt_names[0], "votes": 4},
                    {"text": opt_names[1], "votes": 1},
                ],
            },
        }
    )

    # Twitch finishes first: opt_names[0]=6, opt_names[1]=3. Must WAIT for YouTube!
    with capture_dispatches(mock_game_result={"success": True, "name": opt_names[1]}) as cap_tw:
        tw_res = await hub_runtime.streamerbot_ws.handle_inbound(
            {
                "v": 2,
                "type": "poll_result",
                "payload": {
                    "platform": "twitch",
                    "platform_poll_id": "tw-123",
                    "title": "Name the hero",
                    "status": "completed",
                    "total_votes": 9,
                    "choices": [
                        {"text": opt_names[0], "votes": 6},
                        {"text": opt_names[1], "votes": 3},
                        {"text": opt_names[2], "votes": 0},
                        {"text": opt_names[3], "votes": 0},
                    ],
                },
            }
        )
    assert tw_res["ok"] is True and tw_res["finalized"] is False
    assert cap_tw.game_commands == []
    assert (await hub_runtime.hero_name.get_summary())["poll_active"] is True

    # YouTube finishes: opt_names[0]=2 (total 8), opt_names[1]=7 (total 10 -> WINNER!).
    # Must auto-finalize immediately, send set_hero_name to Game WS, announce to both chats, emit tip_toast!
    with capture_dispatches(mock_game_result={"success": True, "name": opt_names[1]}) as cap_yt:
        yt_res = await hub_runtime.streamerbot_ws.handle_inbound(
            {
                "v": 2,
                "type": "poll_result",
                "payload": {
                    "platform": "youtube",
                    "title": "Name the hero",
                    "status": "completed",
                    "total_votes": 10,
                    "choices": [
                        {"text": opt_names[0], "votes": 2},
                        {"text": opt_names[1], "votes": 7},
                        {"text": opt_names[2], "votes": 1},
                        {"text": opt_names[3], "votes": 0},
                    ],
                },
            }
        )
    assert yt_res["ok"] is True and yt_res["finalized"] is True
    fin = yt_res["result"]
    assert fin["winner"] == opt_names[1]
    assert fin["votes"] == 10
    assert fin["platform_votes"] == {"twitch": 3, "youtube": 7}
    assert fin["game_applied"] is True
    assert fin["announced"] is True

    # Verify Game WS received set_hero_name
    assert len(cap_yt.game_commands) == 1
    assert cap_yt.game_commands[0]["command"] == "set_hero_name"
    assert cap_yt.game_commands[0]["name"] == opt_names[1]

    # Verify Twitch+YouTube chat announcement
    chat_msgs = [m for m in cap_yt.streamerbot_messages if m["type"] == "chat_reply"]
    assert len(chat_msgs) == 1
    assert chat_msgs[0]["payload"]["platform"] == "both"
    assert opt_names[1] in chat_msgs[0]["payload"]["text"]
    assert "Twitch: 3, YouTube: 7" in chat_msgs[0]["payload"]["text"]

    # Verify Companion tip_toast
    toasts = [m for m in cap_yt.companion_messages if m["type"] == "tip_toast"]
    assert len(toasts) == 1
    assert opt_names[1] in toasts[0]["payload"]["title"]

    # State is finalized and persisted
    full = await hub_runtime.hero_name.get_full_state()
    assert full["poll_active"] is False
    assert full["current"] == opt_names[1]
    assert full["last_result"]["winner"] == opt_names[1]


@pytest.mark.asyncio
async def test_single_platform_twitch_live_youtube_offline_finalizes_immediately(hub_runtime: HubRuntime):
    await _seed_pot(hub_runtime)
    ok, poll = await hub_runtime.hero_name.start_poll(4)
    assert ok is True
    poll_id = poll["poll_id"]
    opt_names = [o["name"] for o in poll["options"]]

    # Twitch created, YouTube unavailable (offline)
    await hub_runtime.streamerbot_ws.handle_inbound(
        {"v": 2, "type": "poll_status", "payload": {"poll_id": poll_id, "platform": "twitch", "status": "created"}}
    )
    await hub_runtime.streamerbot_ws.handle_inbound(
        {
            "v": 2,
            "type": "poll_status",
            "payload": {
                "poll_id": poll_id,
                "platform": "youtube",
                "status": "unavailable",
                "error": "No active monitored YouTube broadcast",
            },
        }
    )

    # Twitch completes -> finalizes immediately without waiting for YouTube timeout!
    with capture_dispatches(mock_game_result={"success": True, "name": opt_names[2]}) as cap:
        res = await hub_runtime.streamerbot_ws.handle_inbound(
            {
                "v": 2,
                "type": "poll_result",
                "payload": {
                    "platform": "twitch",
                    "title": "Name the hero",
                    "status": "completed",
                    "choices": [
                        {"text": opt_names[0], "votes": 1},
                        {"text": opt_names[2], "votes": 8},
                    ],
                },
            }
        )
    assert res["finalized"] is True
    assert res["result"]["winner"] == opt_names[2]
    assert res["result"]["votes"] == 8
    assert cap.game_commands[0]["command"] == "set_hero_name"
    assert cap.game_commands[0]["name"] == opt_names[2]


@pytest.mark.asyncio
async def test_fallback_timeout_closes_youtube_and_finalizes_with_latest_poll_update(hub_runtime: HubRuntime):
    """Verify timed YouTube poll_end + fallback auto-finalize if YouTube PollClosed is dropped."""
    created_events: list[dict[str, Any]] = []
    ended_events: list[dict[str, Any]] = []
    applied_names: list[str] = []
    announced: list[str] = []

    async def on_create(p: dict[str, Any]) -> None:
        created_events.append(p)

    async def on_end(p: dict[str, Any]) -> None:
        ended_events.append(p)

    async def on_set_name(n: str) -> dict[str, Any]:
        applied_names.append(n)
        return {"success": True, "name": n}

    async def on_ann(t: str) -> None:
        announced.append(t)

    svc = HeroNameService(
        hub_runtime.db,
        on_poll_create=on_create,
        on_poll_end=on_end,
        on_set_hero_name=on_set_name,
        on_announce=on_ann,
        result_grace_sec=0.05,
        schedule_timers=True,
    )
    for u, n in [("u1", "Alpha"), ("u2", "Bravo"), ("u3", "Charlie"), ("u4", "Delta")]:
        await svc.submit_name(u, n)

    ok, poll = await svc.start_poll(4, duration_sec=60)
    assert ok is True
    opt_names = [o["name"] for o in poll["options"]]
    # Re-arm short timers for fast test execution (0.04s YT end, 0.09s fallback)
    svc._cancel_timers()
    loop = asyncio.get_running_loop()
    svc._yt_end_task = loop.create_task(svc._youtube_end_timer(poll["poll_id"], 0.04))
    svc._fallback_task = loop.create_task(svc._fallback_finalize_timer(poll["poll_id"], 0.12))

    # Twitch completes with opt_names[0]=2; YouTube sends poll_update with opt_names[3]=5 but NEVER sends poll_result
    await svc.handle_poll_result(
        {
            "platform": "twitch",
            "title": "Name the hero",
            "status": "completed",
            "choices": [{"text": opt_names[0], "votes": 2}],
        }
    )
    await svc.handle_poll_update(
        {
            "platform": "youtube",
            "title": "Name the hero",
            "choices": [{"text": opt_names[3], "votes": 5}],
        }
    )

    # Wait for YT end + fallback finalize
    await asyncio.sleep(0.22)
    await svc.stop()

    assert len(ended_events) >= 1
    assert ended_events[0]["platforms"] == ["youtube"]
    assert applied_names == [opt_names[3]]
    assert len(announced) == 1 and opt_names[3] in announced[0]
    st = await svc.get_full_state()
    assert st["poll_active"] is False
    assert st["current"] == opt_names[3]
    assert st["last_result"]["reason"] == "timeout"


def test_admin_streamdeck_and_ws_hero_name_poll_end_to_end(client: TestClient):
    # Submit 4 names via Streamer.bot WS chat messages
    with client.websocket_connect("/ws/streamerbot") as ws:
        ws.send_json(
            {
                "v": 2,
                "type": "hello",
                "payload": {
                    "client": "streamerbot",
                    "version": "1.0.x",
                    "capabilities": ["chat_reply", "tts_speak", "poll_create", "poll_end"],
                },
            }
        )
        for idx, (u, nm) in enumerate(
            [("v1", "Clank"), ("v2", "Bonk"), ("v3", "Fizz"), ("v4", "Glimmer")], start=1
        ):
            ws.send_json(
                {
                    "v": 2,
                    "type": "chat_message",
                    "payload": {"platform": "twitch", "username": u, "message": f"!name {nm}", "message_id": f"m{idx}"},
                }
            )
        # Sync with a ping/pong to guarantee all 4 !name submissions persisted
        ws.send_json({"v": 2, "type": "ping", "payload": {"client_ts": 1}})
        assert ws.receive_json()["type"] == "pong"

        # Manual start via Stream Deck endpoint -> Streamer.bot receives poll_create!
        r_sd = client.post("/api/streamdeck/hero-name/poll/start", json={"duration_sec": 45})
        assert r_sd.status_code == 200
        sd_body = r_sd.json()
        assert sd_body["ok"] is True
        poll_id = sd_body["data"]["poll_id"]
        options = [o["name"] for o in sd_body["data"]["options"]]

        frame = ws.receive_json()
        assert frame["type"] == "poll_create"
        assert frame["payload"]["poll_id"] == poll_id
        assert frame["payload"]["duration_sec"] == 45
        assert set(frame["payload"]["options"]) == set(options)

        # Duplicate start while active returns 400
        r_dup = client.post("/api/admin/hero-name/poll/start", json={})
        assert r_dup.status_code == 400

        # Stream Deck state reflects poll_active=True
        sd_state = client.get("/api/streamdeck/state").json()
        assert sd_state["data"]["hero_name"]["poll_active"] is True

        # Streamer.bot reports YouTube unavailable + Twitch created, then Twitch completes -> chat_reply arrives!
        ws.send_json(
            {
                "v": 2,
                "type": "poll_status",
                "payload": {"poll_id": poll_id, "platform": "twitch", "status": "created", "platform_poll_id": "tw-9"},
            }
        )
        ws.send_json(
            {
                "v": 2,
                "type": "poll_status",
                "payload": {"poll_id": poll_id, "platform": "youtube", "status": "unavailable"},
            }
        )
        ws.send_json(
            {
                "v": 2,
                "type": "poll_result",
                "payload": {
                    "platform": "twitch",
                    "title": "Name the hero",
                    "status": "completed",
                    "choices": [{"text": options[0], "votes": 12}, {"text": options[1], "votes": 3}],
                },
            }
        )
        ann = ws.receive_json()
        assert ann["type"] == "chat_reply"
        assert ann["payload"]["platform"] == "both"
        assert options[0] in ann["payload"]["text"]

        # Admin state reflects winner
        hn = client.get("/api/admin/hero-name").json()
        assert hn["poll_active"] is False
        assert hn["current"] == options[0]

        # Manual finalize when no active poll returns 400
        r_fin_none = client.post("/api/streamdeck/hero-name/poll/finalize", json={})
        assert r_fin_none.status_code == 400

        # Admin /hero-name/apply returns 503 when game disconnected (no crash)
        r_apply = client.post("/api/admin/hero-name/apply", json={})
        assert r_apply.status_code == 503
        assert r_apply.json()["ok"] is False
