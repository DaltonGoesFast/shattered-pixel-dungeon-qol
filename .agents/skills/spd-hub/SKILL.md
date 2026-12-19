---
name: spd-hub
description: >-
  Use this skill when working on the Stream Hub (hub/), FastAPI endpoints, SQLite
  persistence (hub.db), chat commands, economy/points, promos, polls, bestiary,
  earnings, hero-name polls, WS bridges (game_ws, obs_ws, streamerbot_ws,
  casterlabs_ws, companion_ws, viewer_counts), the web control panel (hub/web/),
  or Hub pytest tests.
---

# SPD Stream Hub (`hub/`)

FastAPI + `aiosqlite` central brain on `127.0.0.1:5000`. Owns all persistent state (`runtime/data/hub.db`), economy/command logic, WS bridges to every spoke, and the `/points-config` web control panel. See [docs/WIRE_CONTRACT.md](../../docs/WIRE_CONTRACT.md) for exact schemas.

## Scope & Entry-Point File Map

- **Core App (`hub/app/`):**
  - `main.py` — FastAPI app factory, lifespan startup/shutdown, router & WS mounting, static `hub/web/` serving.
  - `runtime.py` — Shared `HubRuntime` container holding DB handle, event bus, services, and bridge instances.
  - `db.py` — SQLite schema initialization, migrations, and async query helpers (`runtime/data/hub.db`).
  - `config.py` — Config/secrets loading (`runtime/data/config.json`, `runtime/data/secrets.env`).
  - `event_bus.py` — Internal pub/sub fan-out for live state updates.
- **Spoke Bridges (`hub/app/bridges/`):**
  - `companion_ws.py` — `/ws/companion` endpoint for Godot Companion (`state_sync`, live broadcasts, F2 mutations).
  - `streamerbot_ws.py` — `/ws/streamerbot` endpoint for Streamer.bot inbound chat/donations/polls & outbound `chat_reply`/`tts_speak`/`poll_*`.
  - `game_ws.py` — Outbound WS client to Java Game Mod (`ws://127.0.0.1:5001`), `request_id` correlation, `GameStateSnapshot` relay.
  - `obs_ws.py` — OBS WebSocket v5 client (scene tracking, Backtrack replay/clip triggers).
  - `casterlabs_ws.py` — Casterlabs Caffeinated KOI WS client (`:8092`).
  - `viewer_counts.py` — Unified per-platform viewer count aggregation (`twitch`, `youtube`, `tiktok`, stale flags).
- **HTTP Routes (`hub/app/routes/`):**
  - `admin.py` — Control panel REST API (`/api/admin/*`).
  - `streamdeck.py` — Silent Stream Deck HTTP API (`/api/streamdeck/*`).
  - `playalong.py` — Installed-client Play Along API (`/api/playalong/*`).
  - `simulator.py` — Offline event simulator (`POST /api/debug/simulate`).
- **Domain Services (`hub/app/services/`):**
  - `economy.py` — Viewer points, chat commands (`!spawn`, `!fard`, `!summon`, `!kesha`, `!seed`, `!mimic`, `!challenge`, etc.), cooldowns, `spend_enabled`.
  - `promos.py` — Free promos (`default_free_minutes`) and `2x` points timers.
  - `polls.py` & `hero_name.py` — Custom polls and hero-name voting.
  - `bestiary.py`, `earnings.py`, `playalong.py`, `settings_store.py` — Bestiary tracking, donation/sub earnings widget, Play Along state, and `companion_profiles` store.
- **Web Control Panel (`hub/web/`):** `index.html`, `app.js`, `style.css`, and modular UI scripts in `hub/web/js/` (`api.js`, `live.js`, `economy.js`, `bestiary.js`, `obs_companion.js`, `session.js`, `tuning.js`, `topbar.js`, `dev_debug.js`).
- **Tests (`hub/tests/`):** `conftest.py` + `test_*.py` covering DB/config, bridges/WS, economy/promos, admin parity, custom polls, hero name poll, bestiary/earnings, Play Along, simulator routes, viewer counts/Casterlabs, and v1 migration.

## Wire Contract Slice (`docs/WIRE_CONTRACT.md` §0–§8)

- **Canonical Envelope (§0):** `{"v": 2, "type": "...", "ts": <epoch_int>, "payload": {...}}` on `/ws/companion` and `/ws/streamerbot`.
- **Canonical Identifiers:** `platform` in `{"twitch", "youtube", "tiktok", "manual"}`; viewer key `(platform, username_lower)`; currency always integer `amount_cents`; Game WS commands tracked via Hub-generated `request_id`.
- **Key Interfaces:** §1 `/ws/companion`, §2 `/ws/streamerbot`, §3 KOI `:8092`, §4 Game WS `:5001` (flat JSON), §5 `/api/streamdeck/*`, §6 `/api/debug/simulate`, §7 `/api/admin/*`, §8 `/api/playalong/*`.

## Subsystem Invariants & Footguns

- **Single source of truth:** All persistent state (`companion_profiles`, economy balances, promos, `spend_enabled`, counters) lives in `runtime/data/hub.db`. Never read/write v1 `.txt`/`.jsonl`/`.lock` file bridges or UDP `:5100`.
- **TikTok-only on Casterlabs KOI:** `hub/app/bridges/casterlabs_ws.py` must consume `KOI_STATICS` viewer counts plus **TikTok-only** `CHAT`/`DONATION`/`FOLLOW` events. Ignore Twitch/YouTube events on KOI to prevent double-counting with Streamer.bot.
- **Contract sync:** Any change to WS message types, payloads, or `/api/streamdeck/*` endpoints must update `docs/WIRE_CONTRACT.md` in the same change.
- **No secrets or user paths in tracked files:** Credentials belong only in gitignored `runtime/data/secrets.env`.

## Verify & Restart

- **Run full Hub test suite:**
  ```powershell
  hub\.venv\Scripts\python.exe -m pytest hub\tests
  ```
- **Targeted test run:** `hub\.venv\Scripts\python.exe -m pytest hub\tests\test_economy_and_promos.py`
- **What to restart:** Restart **Stream Hub** via `scripts\restart-hub.ps1` (or `restart-hub.bat`). Connected spokes (`companion/`, Streamer.bot, Game WS) auto-reconnect and re-hydrate via `state_sync`.
