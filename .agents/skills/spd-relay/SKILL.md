---
name: spd-relay
description: >-
  Use this skill when working on the Play Along Room-Code Relay (relay/),
  playalong_relay.py, room codes, reserved official or custom public rooms,
  GET /rooms, Cloudflare Tunnel / systemd deployment (playalong-relay.service),
  or test_playalong_relay.py.
---

# Play Along Room-Code Relay (`relay/`)

Standalone WebSocket multiplexing relay (`127.0.0.1:8765` by default behind TLS reverse proxy) enabling broadcasters to host Play Along rooms by dialing **out** and players to join via room code, custom slug, or `official`. See [relay/README.md](../../relay/README.md) for full CLI flags and env vars.

## Scope & Entry-Point File Map

- `relay/playalong_relay.py` — Main async WebSocket + HTTP server (`/host`, `/join/<CODE>`, `/rooms`, `/health`), auth, rate limits, reclaim grace, and `secrets.env` loader.
- `relay/test_playalong_relay.py` — Automated pytest suite for room codes, reserved/custom rooms, reclaim grace, rate limits, and `/rooms`.
- `relay/playalong-relay.service` — Linux `systemd` service unit for production deployment behind TLS (e.g., Cloudflare Tunnel).
- `relay/requirements.txt` — Minimal relay Python dependencies.
- `relay/README.md` — Authoritative protocol, config precedence, and deployment guide.
- **Hub Integration (cross-reference when bridging installed clients):** `hub/app/routes/playalong.py` and `hub/app/services/playalong.py`.

## Protocol Slice

- **Player WebSocket (`/join/<CODE>`):** Carries raw Play Along JSON (`status_ping`, `join`, `player_state`, ...) untouched by the relay.
- **Host Multiplexing WebSocket (`/host`, `/host/<reserved_room>`, `/host/<custom_slug>`):**
  - **Relay → Host:** `{"t":"room","c":"","d":"K7MQ","k":"<reclaim_secret>"}` (or `"official"`), `{"t":"open","c":"<id>"}`, `{"t":"msg","c":"<id>","d":"<raw player text>"}`, `{"t":"close","c":"<id>"}`.
  - **Host → Relay:** `{"t":"auth","d":"<token_or_secret>"}`, `{"t":"msg","c":"<id>","d":"<raw text>"}`, `{"t":"close","c":"<id>"}`, `{"t":"meta","d":{"displayName":...,"version":...,"protocolVersion":2,"hostDepth":...,"inDungeon":...}}`.
- **HTTP Endpoints:**
  - `GET /rooms` — Cached (`PLAY_ALONG_ROOMS_CACHE_SECONDS`, default `4.0s`), IP rate-limited JSON array of live **public** rooms (named + reserved).
  - `GET /health` — Plain text `ok`.

## Subsystem Invariants & Footguns

- **Never log secrets:** Never log `PLAY_ALONG_TOKEN` or host reclaim/custom secrets.
- **Config precedence:** CLI flag → Process env var → `runtime/data/secrets.env` fallback (`--secrets-file` / `PLAY_ALONG_SECRETS_FILE`) → neutral default.
- **`official` flag is relay-authoritative:** Ignore any `"official"` field sent by a host in `meta`; only the relay sets `"official": true` for the token-verified reserved room.
- **Private codes stay hidden:** Random 4-char private codes (alphabet excludes `0`, `O`, `1`, `I`) must never appear in `GET /rooms`.
- **Reclaim grace (`1013`):** While a dropped host is within `reclaim_grace` (default `120s`), `/join/<CODE>` closes players with WS code `1013` ("host reconnecting") and no `join_error` so clients keep retrying.
- **Proxy IP handling:** Behind Cloudflare/reverse proxy, client IP comes from `CF-Connecting-IP` or `X-Forwarded-For`.

## Verify & Restart

- **Run relay tests:**
  ```powershell
  hub\.venv\Scripts\python.exe -m pytest relay\test_playalong_relay.py
  ```
- **Run locally (loads `PLAY_ALONG_TOKEN` from `runtime/data/secrets.env`):**
  ```powershell
  hub\.venv\Scripts\python.exe relay\playalong_relay.py --host 127.0.0.1 --port 8765
  ```
- **What to restart:** Restart the **Play Along Relay** process (local Python process or `playalong-relay.service` in production).
