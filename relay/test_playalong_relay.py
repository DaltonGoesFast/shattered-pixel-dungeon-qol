#!/usr/bin/env python3
"""Tests for Play Along room-code relay: config, auth, and core forwarding.

Run with pytest from the repo root:

    hub\\.venv\\Scripts\\python.exe -m pytest relay/test_playalong_relay.py -v
"""

from __future__ import annotations

import asyncio
import json
import sys
import urllib.request
from pathlib import Path

import pytest
from websockets.asyncio.client import connect
from websockets.exceptions import ConnectionClosed

sys.path.insert(0, str(Path(__file__).resolve().parent))

import playalong_relay
from playalong_relay import Relay, RelayConfig


async def _recv_json(ws, timeout=2.0):
    raw = await asyncio.wait_for(ws.recv(), timeout)
    if not isinstance(raw, str):
        raise AssertionError("expected a text frame, got %r" % (type(raw),))
    return json.loads(raw)


async def _expect_closed(ws, timeout=2.0):
    try:
        await asyncio.wait_for(ws.recv(), timeout)
    except ConnectionClosed as exc:
        return exc
    raise AssertionError("connection stayed open")


def _http_health(port: int) -> str:
    with urllib.request.urlopen("http://127.0.0.1:%d/health" % port, timeout=2) as resp:
        body = resp.read().decode("utf-8")
        if resp.status != 200:
            raise AssertionError("health status %s" % resp.status)
        return body


def _http_rooms(port: int):
    with urllib.request.urlopen("http://127.0.0.1:%d/rooms" % port, timeout=2) as resp:
        body = resp.read().decode("utf-8")
        if resp.status != 200:
            raise AssertionError("rooms status %s" % resp.status)
        return json.loads(body)


async def _start(config: RelayConfig):
    relay = Relay(config)
    server = await relay.start()
    sock = next(iter(server.sockets))
    port = sock.getsockname()[1]
    return relay, server, port


def test_neutral_defaults(tmp_path: Path):
    cfg = RelayConfig()
    assert cfg.host == "127.0.0.1"
    assert cfg.port == 8765
    assert cfg.reserved_room == "official"
    assert cfg.reserved_token == ""
    assert cfg.max_players == 80
    assert cfg.max_message_bytes == 8 * 1024 * 1024
    assert cfg.max_player_message_bytes == 4096
    assert cfg.reclaim_grace == 120.0
    assert cfg.empty_grace == 30.0

    missing_env = tmp_path / "missing.env"
    parsed_cfg = playalong_relay.config_from_env([], environ={}, secrets_file=missing_env)
    assert parsed_cfg == cfg

    assert "dalton" not in playalong_relay.BLOCKED_PUBLIC_NAMES
    assert "daltongoesfast" not in playalong_relay.BLOCKED_PUBLIC_NAMES
    assert "official" in playalong_relay.BLOCKED_PUBLIC_NAMES


def test_secrets_env_loading(tmp_path: Path):
    env_file = tmp_path / "secrets.env"
    env_file.write_text(
        "# Local secrets\n"
        "PLAY_ALONG_TOKEN=\"secret-from-file\"\n"
        "export PLAY_ALONG_HOST='0.0.0.0'\n"
        "PLAY_ALONG_PORT=\n"
        "PLAY_ALONG_RESERVED_ROOM=featured\n"
        "PLAY_ALONG_MAX_PLAYERS=42\n"
        "PLAY_ALONG_EMPTY_GRACE=15.5\n",
        encoding="utf-8",
    )
    parsed = playalong_relay.parse_env_file(env_file)
    assert parsed["PLAY_ALONG_TOKEN"] == "secret-from-file"
    assert parsed["PLAY_ALONG_HOST"] == "0.0.0.0"
    assert parsed["PLAY_ALONG_PORT"] == ""

    cfg = playalong_relay.config_from_env([], environ={}, secrets_file=env_file)
    assert cfg.reserved_token == "secret-from-file"
    assert cfg.host == "0.0.0.0"
    # Blank PLAY_ALONG_PORT= in secrets.env falls back cleanly to neutral default.
    assert cfg.port == 8765
    assert cfg.reserved_room == "featured"
    assert cfg.max_players == 42
    assert cfg.empty_grace == 15.5


def test_env_and_cli_precedence(tmp_path: Path):
    env_file = tmp_path / "secrets.env"
    env_file.write_text(
        "PLAY_ALONG_TOKEN=file-token\n"
        "PLAY_ALONG_HOST=127.0.0.2\n"
        "PLAY_ALONG_PORT=9001\n"
        "PLAY_ALONG_RESERVED_ROOM=FileRoom\n",
        encoding="utf-8",
    )

    # Env overrides secrets.env (including legacy aliases).
    environ = {
        "PLAY_ALONG_SECRETS_FILE": str(env_file),
        "PLAY_ALONG_TOKEN": "env-token",
        "PLAYALONG_RELAY_HOST": "127.0.0.3",
        "PLAYALONG_RELAY_PORT": "9002",
        "PLAYALONG_RESERVED_ROOM": "EnvRoom",
    }
    cfg_env = playalong_relay.config_from_env([], environ=environ)
    assert cfg_env.reserved_token == "env-token"
    assert cfg_env.host == "127.0.0.3"
    assert cfg_env.port == 9002
    assert cfg_env.reserved_room == "envroom"

    # Primary PLAY_ALONG_* keys beat legacy PLAYALONG_* keys in environ.
    environ_primary = dict(environ)
    environ_primary["PLAY_ALONG_HOST"] = "127.0.0.4"
    environ_primary["PLAY_ALONG_PORT"] = "9003"
    environ_primary["PLAY_ALONG_RESERVED_ROOM"] = "PrimaryRoom"
    cfg_primary = playalong_relay.config_from_env([], environ=environ_primary)
    assert cfg_primary.host == "127.0.0.4"
    assert cfg_primary.port == 9003
    assert cfg_primary.reserved_room == "primaryroom"

    # CLI flags override everything, including --secrets-file.
    other_file = tmp_path / "other.env"
    other_file.write_text("PLAY_ALONG_TOKEN=other-file-token\n", encoding="utf-8")
    cfg_cli = playalong_relay.config_from_env(
        [
            "--secrets-file", str(other_file),
            "--host", "127.0.0.5",
            "--port", "9004",
            "--reserved-room", "CliRoom",
            "--token", "cli-token",
        ],
        environ={},
    )
    assert cfg_cli.reserved_token == "cli-token"
    assert cfg_cli.host == "127.0.0.5"
    assert cfg_cli.port == 9004
    assert cfg_cli.reserved_room == "cliroom"

    # --secrets-file works when --token is omitted on CLI.
    cfg_cli_file = playalong_relay.config_from_env(
        ["--secrets-file", str(other_file)],
        environ={},
    )
    assert cfg_cli_file.reserved_token == "other-file-token"

    with pytest.raises(ValueError):
        playalong_relay.config_from_env(["--port", "70000"], environ={}, secrets_file=other_file)


def test_blocked_public_names_and_custom_reserved_room():
    assert playalong_relay.is_blocked_public_name("official")
    assert playalong_relay.is_blocked_public_name("official-host")
    assert playalong_relay.is_blocked_public_name("admin")
    assert playalong_relay.is_blocked_public_name("playalong")
    assert not playalong_relay.is_blocked_public_name("freddy")
    assert not playalong_relay.is_blocked_public_name("alex")

    assert not playalong_relay.is_public_room_name("official")
    assert playalong_relay.is_public_room_name("freddy")
    assert playalong_relay.is_public_room_name("team_alpha-1")

    # Custom reserved room and its lookalikes are blocked from custom public claims.
    assert playalong_relay.is_blocked_public_name("mychannel", "mychannel")
    assert playalong_relay.is_blocked_public_name("mychannel_live", "mychannel")
    assert not playalong_relay.is_public_room_name("mychannel_live", "mychannel")
    assert playalong_relay.is_public_room_name("otherhost", "mychannel")


@pytest.mark.asyncio
async def test_host_and_two_players():
    config = RelayConfig(host="127.0.0.1", port=0, reserved_token="test-secret", max_players=2)
    _relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        health = await asyncio.to_thread(_http_health, port)
        assert health.strip() == "ok", health

        host = await connect(base + "/host", open_timeout=2)
        room = await _recv_json(host)
        assert room["t"] == "room", room
        code = room["d"]
        assert isinstance(code, str) and len(code) == 4, code
        assert all(ch in playalong_relay.ALPHABET for ch in code), code
        assert "0" not in code and "O" not in code and "1" not in code and "I" not in code

        player_a = await connect(base + "/join/" + code.lower(), open_timeout=2)
        opened = await _recv_json(host)
        assert opened["t"] == "open", opened
        id_a = opened["c"]

        player_b = await connect(base + "/join/" + code, open_timeout=2)
        opened_b = await _recv_json(host)
        assert opened_b["t"] == "open", opened_b
        id_b = opened_b["c"]
        assert id_a != id_b

        wire_a = '{"type":"status_ping","protocolVersion":2}'
        wire_b = '{"type":"player_state","username":"Ada"}'
        await player_a.send(wire_a)
        await player_b.send(wire_b)

        forwarded = {}
        for _ in range(2):
            env = await _recv_json(host)
            assert env["t"] == "msg", env
            forwarded[env["c"]] = env["d"]
        assert forwarded[id_a] == wire_a
        assert forwarded[id_b] == wire_b

        reply_a = '{"type":"status_pong","session":{"active":true}}'
        reply_b = '{"type":"world_state","activePlayers":2}'
        await host.send(json.dumps({"t": "msg", "c": id_a, "d": reply_a}))
        await host.send(json.dumps({"t": "msg", "c": id_b, "d": reply_b}))
        got_a = await asyncio.wait_for(player_a.recv(), 2)
        got_b = await asyncio.wait_for(player_b.recv(), 2)
        assert got_a == reply_a
        assert got_b == reply_b
        # Player sockets carry the game protocol, not the host envelope.
        assert '"t"' not in got_a

        await host.send(json.dumps({"t": "close", "c": id_a}))
        closed_a = await _expect_closed(player_a)
        assert closed_a.rcvd is not None

        missing = await connect(base + "/join/ZZZZ", open_timeout=2)
        err = await _recv_json(missing)
        assert err["type"] == "join_error", err
        assert "not" in err["error"].lower() or "no " in err["error"].lower()
        await _expect_closed(missing)

        # Cap is 2. A is gone, B is still in, so one more seat, then full.
        player_c = await connect(base + "/join/" + code, open_timeout=2)
        opened_c = await _recv_json(host)
        assert opened_c["t"] == "open"
        player_d = await connect(base + "/join/" + code, open_timeout=2)
        full = await _recv_json(player_d)
        assert full["type"] == "join_error", full
        assert "full" in full["error"].lower()
        await _expect_closed(player_d)

        await host.close()
        await _expect_closed(player_b)
        await _expect_closed(player_c)
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_reserved_room_disabled_when_token_empty():
    config = RelayConfig(host="127.0.0.1", port=0, reserved_room="official", reserved_token="")
    relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        host = await connect(base + "/host/official", open_timeout=2)
        closed = await _expect_closed(host)
        assert closed.rcvd is not None and closed.rcvd.code == 1011
        assert "official" not in relay.rooms
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_reserved_room_auth_timeout_and_malformed_frame():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_room="official",
        reserved_token="s3cret-token",
        auth_timeout=0.2,
    )
    _relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        silent = await connect(base + "/host/official", open_timeout=2)
        closed_timeout = await _expect_closed(silent, timeout=2.0)
        assert closed_timeout.rcvd is not None and closed_timeout.rcvd.code == 4001

        malformed = await connect(base + "/host/official", open_timeout=2)
        await malformed.send("not-json")
        closed_json = await _expect_closed(malformed)
        assert closed_json.rcvd is not None and closed_json.rcvd.code == 4001

        wrong_type = await connect(base + "/host/official", open_timeout=2)
        await wrong_type.send(json.dumps({"t": "meta", "d": {}}))
        closed_type = await _expect_closed(wrong_type)
        assert closed_type.rcvd is not None and closed_type.rcvd.code == 4001
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_reserved_room():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_room="official",
        reserved_token="s3cret-token",
        max_players=8,
    )
    _relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        bad = await connect(base + "/host/official", open_timeout=2)
        await bad.send(json.dumps({"t": "auth", "d": "nope"}))
        closed = await _expect_closed(bad)
        assert closed.rcvd is not None and closed.rcvd.code == 4001

        # A bad claim must not create the room.
        ghost = await connect(base + "/join/OFFICIAL", open_timeout=2)
        missing = await _recv_json(ghost)
        assert missing["type"] == "join_error"
        await _expect_closed(ghost)

        host = await connect(base + "/host/Official", open_timeout=2)
        await host.send(json.dumps({"t": "auth", "d": "s3cret-token"}))
        room = await _recv_json(host)
        assert room["t"] == "room" and room["d"] == "official", room
        assert "k" not in room

        # Wrong token does not kick the live host.
        attacker = await connect(base + "/host/official", open_timeout=2)
        await attacker.send(json.dumps({"t": "auth", "d": "other"}))
        await _expect_closed(attacker)
        player = await connect(base + "/join/official", open_timeout=2)
        opened = await _recv_json(host)
        assert opened["t"] == "open", opened
        await player.send('{"type":"status_ping"}')
        msg = await _recv_json(host)
        assert msg["t"] == "msg" and msg["d"] == '{"type":"status_ping"}'

        # A valid new claim replaces the host. Players of the old socket drop.
        host2 = await connect(base + "/host/official", open_timeout=2)
        await host2.send(json.dumps({"t": "auth", "d": "s3cret-token"}))
        room2 = await _recv_json(host2)
        assert room2["d"] == "official"
        await _expect_closed(host)
        await _expect_closed(player)

        player2 = await connect(base + "/join/official", open_timeout=2)
        opened2 = await _recv_json(host2)
        assert opened2["t"] == "open"
        await host2.send(json.dumps({
            "t": "msg",
            "c": opened2["c"],
            "d": '{"type":"status_pong","session":{"active":true,"inDungeon":true}}',
        }))
        pong = await asyncio.wait_for(player2.recv(), 2)
        assert '"status_pong"' in pong
        await host2.close()
        await _expect_closed(player2)
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_rate_limit():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_token="t",
        rate_limit=2,
        rate_window=30,
    )
    _relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        first = await connect(base + "/host", open_timeout=2)
        second = await connect(base + "/host", open_timeout=2)
        third = await connect(base + "/host", open_timeout=2)
        closed = await _expect_closed(third)
        assert closed.rcvd is not None and closed.rcvd.code == 1008
        await first.close()
        await second.close()
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_player_frame_limits():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_token="t",
        max_player_message_bytes=64,
        player_msg_rate=2,
        player_msg_burst=4,
    )
    _relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        host = await connect(base + "/host", open_timeout=2)
        room = await _recv_json(host)
        code = room["d"]

        bulky = await connect(base + "/join/" + code, open_timeout=2)
        opened = await _recv_json(host)
        assert opened["t"] == "open"
        try:
            await bulky.send("x" * 200)
        except ConnectionClosed:
            pass
        closed = await _expect_closed(bulky)
        assert closed.rcvd is not None and closed.rcvd.code == 1009
        # The player is dropped. The payload itself is not forwarded.
        notice = await _recv_json(host)
        assert notice["t"] == "close", notice

        fast = await connect(base + "/join/" + code, open_timeout=2)
        opened_fast = await _recv_json(host)
        assert opened_fast["t"] == "open"
        fast_id = opened_fast["c"]
        for i in range(8):
            await fast.send('{"type":"player_state","n":%d}' % i)
        forwarded = 0
        saw_close = False
        deadline = asyncio.get_running_loop().time() + 2
        while asyncio.get_running_loop().time() < deadline and not saw_close:
            try:
                env = await asyncio.wait_for(host.recv(), 0.4)
            except asyncio.TimeoutError:
                break
            env = json.loads(env)
            if env.get("t") == "msg" and env.get("c") == fast_id:
                forwarded += 1
            elif env.get("t") == "close" and env.get("c") == fast_id:
                saw_close = True
        assert forwarded == 2, forwarded
        assert saw_close
        await _expect_closed(fast)
        await host.close()
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_private_room_reclaim():
    config = RelayConfig(host="127.0.0.1", port=0, reserved_token="t")
    _relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        host = await connect(base + "/host", open_timeout=2)
        room = await _recv_json(host)
        code = room["d"]
        secret = room["k"]
        assert isinstance(secret, str) and len(secret) > 8

        player = await connect(base + "/join/" + code, open_timeout=2)
        opened = await _recv_json(host)
        assert opened["t"] == "open"
        await host.close()
        await _expect_closed(player)

        # While the code is held, a retry is not a fatal join_error.
        retry = await connect(base + "/join/" + code, open_timeout=2)
        try:
            raw = await asyncio.wait_for(retry.recv(), 2)
            assert "join_error" not in raw
        except ConnectionClosed as exc:
            assert exc.rcvd is not None and exc.rcvd.code == 1013

        thief = await connect(base + "/host/" + code, open_timeout=2)
        await thief.send(json.dumps({"t": "auth", "d": "nope"}))
        denied = await _expect_closed(thief)
        assert denied.rcvd is not None and denied.rcvd.code == 4001

        host2 = await connect(base + "/host/" + code, open_timeout=2)
        await host2.send(json.dumps({"t": "auth", "d": secret}))
        again = await _recv_json(host2)
        assert again["d"] == code and again["k"] == secret

        player2 = await connect(base + "/join/" + code, open_timeout=2)
        opened2 = await _recv_json(host2)
        assert opened2["t"] == "open"
        await player2.send('{"type":"status_ping"}')
        msg = await _recv_json(host2)
        assert msg["t"] == "msg" and msg["c"] == opened2["c"]
        await host2.close()
        await _expect_closed(player2)
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_named_public_room():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_token="t",
        max_players=8,
        reclaim_grace=120.0,
    )
    relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        first = await connect(base + "/host/freddy", open_timeout=2)
        await first.send(json.dumps({"t": "auth", "d": "nope-secret"}))
        room_first = await _recv_json(first)
        assert room_first["t"] == "room" and room_first["d"] == "freddy", room_first
        assert room_first.get("k") == "nope-secret"
        await first.close()
        await asyncio.sleep(0.05)

        # Name is held for reclaim_grace, not process lifetime.
        assert "freddy" in relay.reclaim

        thief = await connect(base + "/host/freddy", open_timeout=2)
        await thief.send(json.dumps({"t": "auth", "d": "other-secret"}))
        denied = await _expect_closed(thief)
        assert denied.rcvd is not None and denied.rcvd.code == 4001

        host = await connect(base + "/host/Freddy", open_timeout=2)
        await host.send(json.dumps({"t": "auth", "d": "nope-secret"}))
        room = await _recv_json(host)
        assert room["t"] == "room" and room["d"] == "freddy", room

        player = await connect(base + "/join/freddy", open_timeout=2)
        opened = await _recv_json(host)
        assert opened["t"] == "open", opened
        await player.send('{"type":"status_ping"}')
        msg = await _recv_json(host)
        assert msg["t"] == "msg" and msg["d"] == '{"type":"status_ping"}'

        # Matching secret takeovers; old players drop.
        host2 = await connect(base + "/host/freddy", open_timeout=2)
        await host2.send(json.dumps({"t": "auth", "d": "nope-secret"}))
        room2 = await _recv_json(host2)
        assert room2["d"] == "freddy"
        await _expect_closed(host)
        await _expect_closed(player)

        player2 = await connect(base + "/join/FREDDY", open_timeout=2)
        opened2 = await _recv_json(host2)
        assert opened2["t"] == "open"
        await host2.close()
        await _expect_closed(player2)

        # While claimed but offline, joiners wait (not join_error).
        retry = await connect(base + "/join/freddy", open_timeout=2)
        try:
            raw = await asyncio.wait_for(retry.recv(), 2)
            assert "join_error" not in raw
        except ConnectionClosed as exc:
            assert exc.rcvd is not None and exc.rcvd.code == 1013
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_four_char_public_slug_does_not_collide_as_private():
    """A 4-char public slug made of ALPHABET letters (e.g. 'alex') claims as a named room."""
    config = RelayConfig(host="127.0.0.1", port=0, reserved_token="t")
    relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        assert playalong_relay.is_private_room_code("ALEX")
        assert playalong_relay.is_public_room_name("alex")

        host = await connect(base + "/host/alex", open_timeout=2)
        await host.send(json.dumps({"t": "auth", "d": "alex-secret"}))
        room = await _recv_json(host)
        assert room["t"] == "room" and room["d"] == "alex"

        relay.invalidate_rooms_cache()
        listing = await asyncio.to_thread(_http_rooms, port)
        codes = {row["code"]: row for row in listing}
        assert "alex" in codes
        assert codes["alex"]["official"] is False

        await host.close()
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_rooms_list_meta_and_official():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_room="official",
        reserved_token="s3cret-token",
        rooms_cache_seconds=0.5,
        meta_min_interval=0.0,
    )
    relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        # Private room must never appear in /rooms.
        private = await connect(base + "/host", open_timeout=2)
        priv_room = await _recv_json(private)
        priv_code = priv_room["d"]

        named = await connect(base + "/host/freddy", open_timeout=2)
        await named.send(json.dumps({"t": "auth", "d": "named-secret"}))
        named_room = await _recv_json(named)
        assert named_room["d"] == "freddy"

        # Host cannot set official; blocked keys dropped; displayName sanitized.
        await named.send(json.dumps({
            "t": "meta",
            "d": {
                "displayName": "Freddy's Run",
                "version": "4.0.2-QoL",
                "protocolVersion": 2,
                "hostDepth": 7,
                "inDungeon": True,
                "official": True,
                "evilKey": "nope",
            },
        }))
        await asyncio.sleep(0.05)
        relay.invalidate_rooms_cache()
        listing = await asyncio.to_thread(_http_rooms, port)
        codes = {row["code"]: row for row in listing}
        assert priv_code not in codes
        assert "freddy" in codes
        assert codes["freddy"].get("official") is False
        assert codes["freddy"]["displayName"] == "Freddy's Run"
        assert codes["freddy"]["hostDepth"] == 7
        assert codes["freddy"]["inDungeon"] is True
        assert "evilKey" not in codes["freddy"]

        host = await connect(base + "/host/official", open_timeout=2)
        await host.send(json.dumps({"t": "auth", "d": "s3cret-token"}))
        official_room = await _recv_json(host)
        assert official_room["d"] == "official"
        await host.send(json.dumps({
            "t": "meta",
            "d": {"displayName": "Official Stream", "official": False},
        }))
        await asyncio.sleep(0.05)
        relay.invalidate_rooms_cache()
        listing = await asyncio.to_thread(_http_rooms, port)
        codes = {row["code"]: row for row in listing}
        assert codes["official"]["official"] is True
        assert codes["official"]["displayName"] == "Official Stream"

        # Blocked public names refuse host path.
        blocked = await connect(base + "/host/official-host", open_timeout=2)
        closed = await _expect_closed(blocked)
        assert closed.rcvd is not None and closed.rcvd.code == 1008

        await private.close()
        await named.close()
        await host.close()
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_empty_grace_keeps_live_host():
    """A connected host stays joinable after the last player leaves."""
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_token="t",
        empty_grace=0.4,
        reclaim_grace=120.0,
    )
    relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        host = await connect(base + "/host/emptyroom", open_timeout=2)
        await host.send(json.dumps({"t": "auth", "d": "secret-empty"}))
        room = await _recv_json(host)
        assert room["d"] == "emptyroom"
        assert "emptyroom" in relay.rooms

        # Never joined: room stays open past empty_grace.
        await asyncio.sleep(0.7)
        assert "emptyroom" in relay.rooms

        player = await connect(base + "/join/emptyroom", open_timeout=2)
        opened = await _recv_json(host)
        assert opened["t"] == "open"
        await player.close()
        close_env = await _recv_json(host)
        assert close_env["t"] == "close"

        # Host still in the lobby: same name and code accept another player.
        await asyncio.sleep(0.7)
        assert "emptyroom" in relay.rooms
        assert playalong_relay.host_still_connected(relay.rooms["emptyroom"])

        player2 = await connect(base + "/join/emptyroom", open_timeout=2)
        opened2 = await _recv_json(host)
        assert opened2["t"] == "open"
        await player2.close()
        close_env2 = await _recv_json(host)
        assert close_env2["t"] == "close"
        assert "emptyroom" in relay.rooms

        await host.close()
        for _ in range(20):
            if "emptyroom" not in relay.rooms:
                break
            await asyncio.sleep(0.05)
        assert "emptyroom" not in relay.rooms
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_named_room_frees_after_reclaim():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_token="t",
        reclaim_grace=0.3,
        empty_grace=0,  # reclaim test holds an empty host briefly
    )
    relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        host = await connect(base + "/host/freddy", open_timeout=2)
        await host.send(json.dumps({"t": "auth", "d": "old-secret"}))
        room = await _recv_json(host)
        assert room["d"] == "freddy"
        assert room.get("k") == "old-secret"
        await host.close()
        for _ in range(20):
            if "freddy" in relay.reclaim:
                break
            await asyncio.sleep(0.05)
        assert "freddy" in relay.reclaim

        await asyncio.sleep(0.45)
        assert not relay._secret_locked("freddy")

        # New secret can claim after reclaim expires.
        host2 = await connect(base + "/host/freddy", open_timeout=2)
        await host2.send(json.dumps({"t": "auth", "d": "new-secret"}))
        room2 = await _recv_json(host2)
        assert room2["d"] == "freddy" and room2.get("k") == "new-secret"
        await host2.close()
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_slow_player_does_not_stall_room():
    """A player that never reads must not block frames for everyone else."""
    config = RelayConfig(host="127.0.0.1", port=0, reserved_token="t")
    _relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        host = await connect(base + "/host", open_timeout=2)
        room = await _recv_json(host)
        code = room["d"]

        slow = await connect(base + "/join/" + code, open_timeout=2)
        opened_slow = await _recv_json(host)
        assert opened_slow["t"] == "open"
        fast = await connect(base + "/join/" + code, open_timeout=2)
        opened_fast = await _recv_json(host)
        assert opened_fast["t"] == "open"

        # More than the per-player outbound cap, and enough bytes that a
        # blocking send would fill the slow socket and stall the host reader.
        blob = "S" * 3000
        for i in range(20):
            await host.send(json.dumps({
                "t": "msg",
                "c": opened_slow["c"],
                "d": blob + str(i),
            }))
        await host.send(json.dumps({
            "t": "msg",
            "c": opened_fast["c"],
            "d": '{"type":"world_state","n":1}',
        }))
        got = await asyncio.wait_for(fast.recv(), 2)
        assert "world_state" in got
        # The slow socket never reads, so a server close frame would sit
        # behind those bytes. Close it from this side.
        await slow.close()
        await host.close()
        await _expect_closed(fast)
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_outbound_queue_bounds_bytes():
    """Huge host frames are not copied onto player queues."""
    relay, server, port = await _start(RelayConfig(host="127.0.0.1", port=0, reserved_token="t"))
    base = "ws://127.0.0.1:%d" % port
    try:
        host = await connect(base + "/host", open_timeout=2)
        room = await _recv_json(host)
        code = room["d"]
        slow = await connect(base + "/join/" + code, open_timeout=2)
        opened = await _recv_json(host)
        cid = opened["c"]

        huge = "H" * (playalong_relay.PLAYER_OUTBOUND_MAX_FRAME_BYTES + 32)
        await host.send(json.dumps({"t": "msg", "c": cid, "d": huge}))
        chunk = "B" * 20000
        for i in range(30):
            await host.send(json.dumps({"t": "msg", "c": cid, "d": chunk + str(i)}))
        await asyncio.sleep(0.05)

        queued = relay.rooms[code].players[cid]
        assert queued.outbound_bytes <= playalong_relay.PLAYER_OUTBOUND_MAX_BYTES
        assert len(queued.outbound) <= playalong_relay.PLAYER_OUTBOUND_MAX
        for item in queued.outbound:
            assert len(item.encode("utf-8")) <= playalong_relay.PLAYER_OUTBOUND_MAX_FRAME_BYTES
            assert not item.startswith("H" * 64)

        await host.send(json.dumps({
            "t": "msg",
            "c": cid,
            "d": '{"type":"world_state","n":1}',
        }))
        # Drain whatever is already buffered, then the snapshot must arrive
        # without the dropped oversized frame in front of it forever.
        deadline = asyncio.get_running_loop().time() + 2
        saw_state = False
        while asyncio.get_running_loop().time() < deadline:
            try:
                got = await asyncio.wait_for(slow.recv(), 0.5)
            except asyncio.TimeoutError:
                break
            assert len(got.encode("utf-8")) <= playalong_relay.PLAYER_OUTBOUND_MAX_FRAME_BYTES
            if "world_state" in got:
                saw_state = True
                break
        assert saw_state
        await slow.close()
        await host.close()
    finally:
        server.close()
        await server.wait_closed()


@pytest.mark.asyncio
async def test_reserved_lookalike_public_room_requires_reserved_token():
    config = RelayConfig(
        host="127.0.0.1",
        port=0,
        reserved_room="dalton",
        reserved_token="dalton-secret",
        rooms_cache_seconds=0.5,
        meta_min_interval=0.0,
    )
    relay, server, port = await _start(config)
    base = "ws://127.0.0.1:%d" % port
    try:
        # Wrong or empty token cannot claim dalton_lobby.
        bad = await connect(base + "/host/dalton_lobby", open_timeout=2)
        await bad.send(json.dumps({"t": "auth", "d": "wrong-secret"}))
        closed = await _expect_closed(bad)
        assert closed.rcvd is not None and closed.rcvd.code == 4001

        empty = await connect(base + "/host/dalton_lobby", open_timeout=2)
        await empty.send(json.dumps({"t": "auth", "d": ""}))
        closed_empty = await _expect_closed(empty)
        assert closed_empty.rcvd is not None and closed_empty.rcvd.code == 4001

        # Generic blocked names still close with 1008 even when reserved_room is dalton.
        admin = await connect(base + "/host/admin", open_timeout=2)
        closed_admin = await _expect_closed(admin)
        assert closed_admin.rcvd is not None and closed_admin.rcvd.code == 1008

        official = await connect(base + "/host/official", open_timeout=2)
        closed_official = await _expect_closed(official)
        assert closed_official.rcvd is not None and closed_official.rcvd.code == 1008

        # Matching reserved token claims dalton_lobby as a non-official public room.
        host = await connect(base + "/host/dalton_lobby", open_timeout=2)
        await host.send(json.dumps({"t": "auth", "d": "dalton-secret"}))
        room = await _recv_json(host)
        assert room["t"] == "room" and room["d"] == "dalton_lobby"

        await host.send(json.dumps({"t": "meta", "d": {"displayName": "Dalton"}}))
        await asyncio.sleep(0.05)
        relay.invalidate_rooms_cache()
        listing = await asyncio.to_thread(_http_rooms, port)
        codes = {row["code"]: row for row in listing}
        assert "dalton_lobby" in codes
        assert codes["dalton_lobby"]["official"] is False
        assert codes["dalton_lobby"]["displayName"] == "Dalton"

        # Players can join /join/dalton_lobby while live.
        player = await connect(base + "/join/dalton_lobby", open_timeout=2)
        opened = await _recv_json(host)
        assert opened["t"] == "open"
        await player.send('{"type":"status_ping","protocolVersion":2}')
        msg = await _recv_json(host)
        assert msg["t"] == "msg" and msg["c"] == opened["c"]

        await player.close()
        await host.close()
    finally:
        server.close()
        await server.wait_closed()


if __name__ == "__main__":
    sys.exit(pytest.main([__file__, "-v"]))
