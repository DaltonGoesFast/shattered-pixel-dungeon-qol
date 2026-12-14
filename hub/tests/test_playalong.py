"""Tests for Play Along REST endpoints, !link flow, reply suppression, and Streamer.bot WS dedupe."""
from __future__ import annotations

import pytest

from hub.app.bridges.streamerbot_ws import StreamerbotWSBridge
from hub.app.event_bus import capture_dispatches


class _FakeWebSocket:
    def __init__(self, *, fail_send: bool = False):
        self.accepted = False
        self.closed = False
        self.fail_send = fail_send
        self.sent: list[dict] = []

    async def accept(self) -> None:
        self.accepted = True

    async def close(self, code: int = 1000, reason: str = "") -> None:
        self.closed = True

    async def send_json(self, data: dict) -> None:
        if self.fail_send:
            raise RuntimeError("socket closed")
        self.sent.append(data)


@pytest.mark.asyncio
async def test_streamerbot_bridge_single_delivery_without_force_closing_peer():
    """Two simultaneous Streamer.bot sockets must not ping-pong or duplicate outbound messages."""
    bridge = StreamerbotWSBridge()
    ws1 = _FakeWebSocket()
    ws2 = _FakeWebSocket()

    await bridge.connect(ws1)
    await bridge.connect(ws2)

    assert ws1.accepted and ws2.accepted
    assert not ws1.closed  # Do not force-close peer (avoids 30s reconnect ping-pong)
    assert bridge.connected

    await bridge.send_chat_reply("youtube", "@viewer spawned a rat!")
    assert len(ws2.sent) == 1
    assert len(ws1.sent) == 0

    # If the newest socket fails, bridge prunes it and falls back to the older healthy socket once.
    ws2.fail_send = True
    await bridge.send_chat_reply("youtube", "@viewer second message")
    assert len(ws1.sent) == 1
    assert ws1.sent[0]["payload"]["text"] == "@viewer second message"
    assert len(bridge._clients) == 1


def test_playalong_link_and_client_state_and_unlink(client):
    token = "client-token-abc-123"

    # Unlinked initially
    st0 = client.get("/api/playalong/client-state", params={"token": token, "depth": 2})
    assert st0.status_code == 200
    body0 = st0.json()
    assert body0["user"]["linked"] is False
    assert body0["spend_disabled"] is False
    assert "heal" in body0["costs"]
    assert "rat" in body0["monster_costs"]
    assert "rat" in body0["champion_costs"]
    assert "level" in body0["bestiary"]

    # Request a 6-char link code
    lr = client.post("/api/playalong/link-request", json={"token": token})
    assert lr.status_code == 200
    lr_body = lr.json()
    assert lr_body["ok"] is True
    code = lr_body["code"]
    assert len(code) == 6
    assert lr_body["expires_in"] == 300

    # Redeem via !link <code> in chat (through simulator)
    sim = client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {
                "platform": "youtube",
                "username": "Jake_Krause",
                "message": f"!link {code}",
                "is_subscriber": True,
            },
        },
    )
    assert sim.status_code == 200
    sim_body = sim.json()
    assert sim_body["ok"] is True
    sb_msgs = sim_body["dispatched"]["streamerbot_messages"]
    assert len(sb_msgs) == 1
    assert "Linked!" in sb_msgs[0]["payload"]["text"]

    # Now client-state reports linked user
    st1 = client.get("/api/playalong/client-state", params={"token": token, "depth": 2})
    assert st1.status_code == 200
    u = st1.json()["user"]
    assert u["linked"] is True
    assert u["username"] == "Jake_Krause"
    assert u["platform"] == "youtube"

    # Listed in linked-clients & removable via DELETE
    listed = client.get("/api/playalong/linked-clients").json()
    assert listed["ok"] is True
    assert any(c["username"] == "Jake_Krause" for c in listed["clients"])

    unlinked = client.delete("/api/playalong/linked-clients/Jake_Krause").json()
    assert unlinked == {"ok": True, "removed": 1}

    st2 = client.get("/api/playalong/client-state", params={"token": token}).json()
    assert st2["user"]["linked"] is False


@pytest.mark.asyncio
async def test_playalong_client_command_suppresses_chat_reply(hub_runtime):
    """In-game Play Along commands must not spam YouTube/Twitch chat."""
    token = "tok-silent-cmd"
    lr = await hub_runtime.playalong.create_link_code(token)
    assert lr["ok"] is True

    redeem = await hub_runtime.playalong.redeem_link_code(
        code=lr["code"],
        username="Sixsoul",
        platform="youtube",
        is_sub=True,
        is_member=True,
    )
    assert redeem["ok"] is True

    viewer = await hub_runtime.db.get_or_create_viewer("youtube", "Sixsoul")
    viewer["chat_points"] = 200
    viewer["donor_points"] = 50
    await hub_runtime.db.upsert_viewer(viewer)

    with capture_dispatches() as cap:
        res = await hub_runtime.playalong.execute_client_command(
            token=token,
            raw_message="!points",
        )

    assert res["ok"] is True
    assert "Chat: 300" in res["message"]
    assert res["pts"] == 350
    assert cap.streamerbot_messages == []


def test_playalong_milestone_and_kill_exp_rewards(client):
    token = "tok-rewards-1"
    code = client.post("/api/playalong/link-request", json={"token": token}).json()["code"]
    client.post(
        "/api/debug/simulate",
        json={
            "source": "streamerbot",
            "event_type": "chat_message",
            "payload": {
                "platform": "twitch",
                "username": "r110",
                "message": f"!link {code}",
            },
        },
    )

    # Boss milestone (chat pts) awards once per session
    m1 = client.post(
        "/api/playalong/milestone-reward",
        json={"sessionId": "sess-1", "token": token, "username": "r110", "milestone": "goo"},
    ).json()
    assert m1["ok"] is True
    assert m1["awarded"] == 100
    assert m1["kind"] == "chat"

    m2 = client.post(
        "/api/playalong/milestone-reward",
        json={"sessionId": "sess-1", "token": token, "username": "r110", "milestone": "goo"},
    ).json()
    assert m2["ok"] is False
    assert m2["reason"] == "already_claimed"

    # Victory milestone (donor pts)
    v1 = client.post(
        "/api/playalong/milestone-reward",
        json={"sessionId": "sess-1", "token": token, "username": "r110", "milestone": "victory"},
    ).json()
    assert v1["ok"] is True
    assert v1["awarded"] == 50
    assert v1["kind"] == "donor"

    # Kill EXP batch (donor pts)
    k1 = client.post(
        "/api/playalong/kill-exp-reward",
        json={"sessionId": "sess-1", "token": token, "username": "r110", "exp": 25, "depth": 3},
    ).json()
    assert k1["ok"] is True
    assert k1["awarded"] == 25
    assert k1["exp"] == 25
    assert k1["depth"] == 3
