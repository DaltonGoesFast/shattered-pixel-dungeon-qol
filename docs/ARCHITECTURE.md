# SPD Stream Ecosystem 2.0 — Architecture

> [!NOTE]
> This living document describes the **SPD Stream Ecosystem 2.0** implementation in `hub/`, `companion/`, `core/` + `desktop/`, `stack/`, `scripts/`, `relay/`, and `tools/vod/`.  
> For exact JSON schemas on every WebSocket and HTTP interface, see [WIRE_CONTRACT.md](WIRE_CONTRACT.md). For the original locked architectural decisions, see [V2_BLUEPRINT.md](V2_BLUEPRINT.md).

---

## 1. Hub-and-Spoke Topology

Every live component connects exclusively to **Stream Hub** (`hub/`, FastAPI + `aiosqlite` on `127.0.0.1:5000`) over a single WebSocket or silent localhost HTTP transport:

```mermaid
flowchart LR
    Game["Game Mod (Java)<br/>WS :5001"] <-->|"Outbound WS (game_ws.py)"| Hub
    OBS["OBS Studio 32.2.2 Portable<br/>WS v5 :4455 (5 plugins)"] <-->|"Outbound WS (obs_ws.py)"| Hub
    SB["Streamer.bot (2-Action Pipe)<br/>ws://127.0.0.1:5000/ws/streamerbot"] <-->|"Inbound WS (streamerbot_ws.py)"| Hub
    SB -->|"Native Speak (:7580)"| Speaker["Speaker.bot TTS"]
    Caster["Native TikTokLiveBridge<br/>(tiktok_live.py)"] -->|"TikTok Chat, Gifts, Follows, Viewers"| Hub
    Hub -->|"Browser Sources (/chat-overlay<br/>+ WS /ws/chat)"| OBS
    APIs["Twitch Helix &amp; YouTube Data APIs"] -->|"Polling (viewer_counts.py)"| Hub
    SD["Stream Deck<br/>(Silent HTTP)"] -->|"POST/GET /api/streamdeck/*"| Hub
    Admin["Browser Admin UI<br/>/points-config · Inspector · Simulator"] <-->|"HTTP + /ws/inspector"| Hub

    Hub["Stream Hub (FastAPI + SQLite)<br/>127.0.0.1:5000 · runtime/data/hub.db"] <-->|"Single WS /ws/companion<br/>(companion_ws.py)"| Godot["Godot 4 Companion<br/>Main 1920x1080 + Vertical 1080x1920<br/>+ CompanionAudio SFX"]
    Godot -.->|"Window Capture + Audio"| OBS
```

### Single-Wire Spoke Responsibilities

| Spoke | Transport & Implementation | Responsibilities | Forbidden in 2.0 |
|---|---|---|---|
| **Stream Hub** (`hub/`) | `127.0.0.1:5000` (`hub/app/main.py`, `hub/app/runtime.py`) | Owns SQLite `runtime/data/hub.db`, chat economy, Bestiary, earnings, promos, hero naming, Companion profiles, OBS rules, Event Simulator, and Admin UI | UDP `:5100`, file bridges, committed secrets |
| **Game Mod** (`core/`, `desktop/`) | `ws://127.0.0.1:5001` (`StreamingServer.java` ← `hub/app/bridges/game_ws.py`) | Streams `GameStateSnapshot` (~1 Hz), `ui_state`, `ui_layout`, `hero_died`, `boss_slain`; executes flat-JSON commands with `request_id` correlation | Direct Godot/OBS/bot connections |
| **Godot Companion** (`companion/`) | `ws://127.0.0.1:5000/ws/companion` (`companion/scripts/hub_client.gd` → `companion_ws.py`) | Renders Main (1920×1080) & Vertical (1080×1920) overlays, syncs **F2** settings live, plays all SFX via `CompanionAudio` (`companion_audio.gd`) | Direct Game/OBS/TikTok WS, HTTP polling, `.txt` files, local API secrets |
| **OBS Portable** (`stack/obs/`) | `ws://127.0.0.1:4455` (`hub/app/bridges/obs_ws.py`) | OBS Studio 32.2.2 `--portable` with **5 plugins only** (`aitum-multistream`, `vertical-canvas`, `source-clone`, `jrdockie`, `streamdeck-obs`); Hub drives scene relay, inventory crop, dynamic UI visibility/filters, and displays `/chat-overlay?slot=main\|vertical` browser sources | `advanced-scene-switcher`, hardcoded user paths, committed stream keys (`service.json`) |
| **Streamer.bot** (`stack/streamerbot/`) | `ws://127.0.0.1:5000/ws/streamerbot` (`streamerbot_ws.py`) | Thin 2-action pipe (`HubInboundForwarder.cs` + `HubOutboundExecutor.cs`) for Twitch/YouTube events (incl. optional `user_color`, `emotes`, `badges`), chat replies, and native **Speaker.bot → Speak** (`127.0.0.1:7580`) | Economy logic, `curl.exe`, temp `*_body.json` files, TikTok ingestion |
| **TikTok Live (`TikTokLiveBridge`)** | Native `TikTokLive` client (`hub/app/bridges/tiktok_live.py`) | Direct TikTok Live ingestion (`CommentEvent`, streak-deduped `GiftEvent`, `FollowEvent`, `RoomUserSeqEvent`, `LiveEndEvent`) with live-status auto-polling and manual `/api/admin/tiktok/*` controls | Processing Twitch/YouTube events (prevents double-counting with Streamer.bot) |
| **Hub Chat Overlay** (`hub/`) | `GET /chat-overlay?slot=main\|vertical` + `WS /ws/chat` (`chat_overlay.py`) | Multi-platform OBS browser source overlay with SPD Pixel font, outline/drop shadow, platform icons/colors, Bestiary crowns, YouTube custom emojis & member armor badges, and block-by-default `command_whitelist` + `reply_whitelist` | External third-party widget loaders (Casterlabs) |
| **Viewer Counts** | HTTPS polling (`hub/app/bridges/viewer_counts.py`) | Polls Twitch Helix and YouTube Data API v3 every `viewer_poll_interval_sec` (default `30s`) and merges TikTok counts from `TikTokLiveBridge` | Storing API credentials in Godot or Git |
| **Stream Deck** (`stack/streamdeck/`) | Silent HTTP `http://127.0.0.1:5000/api/streamdeck/*` (`hub/app/routes/streamdeck.py`) | Triggers promos, spend pause/resume, 2× points, profile switches, Companion SFX, and streamer debug actions | PowerShell/cmd flashes, `.bat` scripts, `.txt` duration files |

---

## 2. Hub Internals & Audio / TTS Ownership

### Core Services (`hub/app/services/`)

- **`economy.py` (`EconomyService`)**: Routes Twitch, YouTube, and TikTok chat commands through one pipeline (`!spawn`, `!champion`, `!fard`, `!summon`, `!kesha`, `!seed`, `!mimic`, `!challenge`, `!pact`, `!catchup`, `!name`, `!bank`, `!givepoints`, `!points`, `!doublepoints`, plus all spend commands). Reserves points up front (chat points first, then donor points), awaits Game WS `request_id` confirmation (default `5.0s` timeout), refunds on failure/disconnect, and suppresses `chat_reply` when `platform == "tiktok"`.
- **`bestiary.py` (`BestiaryService`)**: Tracks co-op Bestiary XP bar (`level`, `bar_xp`, `bar_threshold`), zone unlocks (Sewers → Prison → Caves → Metro → Halls), Sprint race & Hall of Fame, rolling Heat window (personal 2× points), per-user bar cap (`0.25`), soft-floor catch-up bonus, pip/level-up Shatter Events, and `summon_march` payloads.
- **`earnings.py` (`EarningsService`)**: Records paid events (`superchat`, `cheer`, `sub`, `resub`, `membership`, `gifted_subs`, `gifted_membership`, `tiktok_gift`, `manual`) with 60s `event_id` idempotency, USD conversion, monthly auto-rollover, top donor leaderboard, `donor_points` awards, Godot `paid_notice` alerts, and `tts_speak` calls.
- **`promos.py` (`PromoService`)**: Manages timed free command/monster promos, `default_free_minutes`, global `double_points` countdown, and `spend_enabled` pause/resume.
- **`hero_name.py` (`HeroNameService`)**: Collects `!name` submissions, enforces length/charset/blocklist validation, and runs the post-Goo 4-option naming poll.
- **`settings_store.py` (`SettingsStore`)**: Single source of truth for Godot Companion profiles and settings (`companion_profiles`), stripping forbidden secret fields and broadcasting `settings_sync` with revision tracking to both Godot **F2** and `/points-config`.
- **`chat_overlay.py` (`ChatOverlayService`)**: Persists `chat_overlay_config` in `economy_config` (deep-merged defaults), manages a 40-item history ring buffer, tracks Bestiary Sprint/Heat crowns, resolves YouTube custom emojis (`/static/assets/yt_emotes/`) and armor tenure badges (`/static/assets/yt_badges/` via `counters_state["youtube_member_months"]`), suppresses raw bot echoes so Hub-tagged replies are authoritative, and fans out updates over `WS /ws/chat`.

### Audio & TTS Split

- **All Stream SFX (`CompanionAudio`)**: Sound assets live in `companion/assets/sounds/` (`fart-with-reverb.mp3`, `ShatterEvent1.mp3`, `teleport.mp3`, `levelup.mp3`, `alert.mp3`, `badge.mp3`, `gold.mp3`, `mimic.mp3`, `tik-tok-button.mp3`). Hub broadcasts `play_sfx` over `/ws/companion`, and `companion/scripts/companion_audio.gd` plays them on the configured output device.
- **All TTS (`Speaker.bot`)**: Hub emits `tts_speak` over `/ws/streamerbot`; Streamer.bot's `HubOutboundExecutor` calls `CPH.TtsSpeak`, routing TTS to Speaker.bot (`127.0.0.1:7580`) for Twitch/YouTube donations, TikTok gifts, Stream Deck promo announcements, and milestones.

---

## 3. SQLite 9-Table Schema (`runtime/data/hub.db`)

Defined in `hub/app/db.py` with `PRAGMA journal_mode = WAL`, `PRAGMA foreign_keys = ON`, and `PRAGMA busy_timeout = 5000`:

| # | Table | Primary Key / Unique Keys | Stored State |
|---|---|---|---|
| 1 | `viewers` | `(platform, username_lower)` PK | `username`, `chat_points`, `donor_points`, `last_activity_ts`, `total_summons`, `sprint_xp`, `heat_xp`, `role` |
| 2 | `economy_config` | `key` PK | JSON values (`value_json`, `updated_ts`) for command/monster costs, cooldowns, caps, `spawn_scale`, `bestiary_config`, `earnings_config`, `play_along_rewards`, `play_along_catchup` |
| 3 | `active_promos` | `cost_key` PK | `free_until_ts`, `meta_json`, `updated_ts` (plus global `__global__` row for `double_points_until_ts`, `spend_enabled`, `default_free_minutes`) |
| 4 | `earnings_events` | `id` PK, `event_id` UNIQUE | `month_key (YYYY-MM)`, `platform`, `kind`, `donor_name`, `amount_cents`, `meta_json`, `created_ts` |
| 5 | `bestiary_state` | `key` PK | `current` progression/sprint/heat/hall-of-fame state and `summon_events` recent march ring buffer |
| 6 | `companion_profiles` | `profile_name` PK | `is_active`, `revision`, `settings_json`, `updated_ts` (`ui`, `ui_vertical`, `audio`) |
| 7 | `obs_ui_rules` | `rule_key` PK | `inv_layout` (inventory crop geometry) and `ui_actions` (dynamic scene/window rules) |
| 8 | `counters_state` | `key` PK | `total_fard`, `nine_challenge_deaths`, `streamer_chat_score`, `hero_name_state`, `session_state` |
| 9 | `audit_log` | `id` PK | Structured ring buffer (`ts`, `category`, `source`, `event_type`, `platform`, `username`, `summary`, `payload_json`) for the Live Inspector |

---

## 4. Configuration, Secrets & Runtime Layout

- **Tracked config defaults (`hub/app/config.py`)**: Reads `runtime/data/config.json` (or `HUB_DATA_DIR` override) for `host` (`127.0.0.1`), `port` (`5000`), `game_ws_url` (`ws://127.0.0.1:5001`), `obs_ws_url` (`ws://127.0.0.1:4455`), `tiktok_cents_per_coin` (`0.5`), `tiktok_poll_interval_sec` (`30.0`), `game_command_timeout_sec` (`5.0`), `viewer_poll_interval_sec` (`30.0`), `enable_outbound_bridges` (`true`), `bot_username`, and `commands_doc_url`.
- **Gitignored secrets (`runtime/data/secrets.env`)**: Holds `OBS_WS_PASSWORD`, `TIKTOK_USERNAME`, `EULERSTREAM_API_KEY`, `TWITCH_CLIENT_ID` / `TWITCH_CLIENT_SECRET` / `TWITCH_CHANNEL`, `YOUTUBE_API_KEY` / `YOUTUBE_CHANNEL_ID`, and `PLAY_ALONG_TOKEN` (also supports environment variable overrides).
- **OBS Template Hydration (`scripts/setup.ps1`)**: Hydrates `stack/obs/` templates into `runtime/obs-portable/config/obs-studio/` replacing `{{ROOT}}` and `{{OBS_WS_PASSWORD}}`, and skips `service.json` so stream keys are never committed.

---

## 5. Startup Order & Watchdog Recovery

`scripts/launch-stream.ps1` starts the portable rig in order:

1. **Stream Hub** (`hub/.venv/Scripts/python.exe -m uvicorn hub.app.main:app --host 127.0.0.1 --port 5000`), polling `GET /health` until HTTP `200` (default timeout `25s`).
2. **Godot Companion** (`companion/build/*.exe`, `-GodotExe`, `GODOT_EXE`, or `godot4` on `PATH`).
3. **OBS Studio 32.2.2 Portable** (`runtime/obs-portable/bin/64bit/obs64.exe --portable`).
4. **Streamer.bot** (`runtime/streamerbot/Streamer.bot.exe`).
5. **Speaker.bot** (`runtime/speakerbot/Speaker.bot.exe`).

### Failure & Mid-Stream Recovery

- **Hub Watchdog**: `scripts/launch-stream.ps1` tees Hub stdout/stderr to `runtime/data/logs/hub.log`. If the Hub process exits unexpectedly, the watchdog restarts it in **`1s`** (backing off to **`5s`** if 5+ crashes occur within 20s) without closing OBS, the game, or bots. Pressing `Ctrl+C` cleanly stops Hub while leaving OBS live.
- **Godot Restart / Reconnect**: `hub_client.gd` reconnects to `/ws/companion` automatically; `CompanionWSBridge.connect()` immediately sends an atomic `state_sync` frame **before** registering the socket for broadcasts, restoring active profile, settings, game snapshot, Bestiary, earnings, viewer counts, promos, spend state, counters, and OBS scene.
- **Bridge Reconnect Loops**:
  - `GameWSBridge`: reconnects every `2.0s`; clears pending command futures with `"Game disconnected."` on drop so points are refunded cleanly.
  - `OBSWSBridge`: reconnects every `3.0s`, re-authenticates OBS WS v5, and fetches `GetCurrentProgramScene`.
  - `TikTokLiveBridge`: auto-polls TikTok live status every `tiktok_poll_interval_sec` while offline, connects automatically when live, and resets to polling on disconnect or `LiveEndEvent`.
  - **Streamer.bot**: `SPD Stream Hub` client auto-reconnects every `2s` and fires `hello`.

---

## 6. Offline Testing & Related Docs

- **Offline Event Simulator**: `POST /api/debug/simulate` (`hub/app/routes/simulator.py`) injects synthetic `streamerbot`, `tiktok`, `game`, `obs`, or `streamdeck` events (with optional `mock_game_result`) and captures all outbound `companion_messages`, `streamerbot_messages`, and `game_commands`.
- **Related Docs**:
  - [WIRE_CONTRACT.md](WIRE_CONTRACT.md) — Exact v2 JSON schemas & endpoint contracts
  - [QUICKSTART.md](QUICKSTART.md) — Clean setup, v1 migration, launch, and dry-run guide
  - [COMMANDS.md](COMMANDS.md) — Viewer chat commands, monster costs, and Stream Deck HTTP actions
  - [PLAY_ALONG.md](PLAY_ALONG.md) — Play Along mode, relay server, and catch-up configuration
  - [V2_BLUEPRINT.md](V2_BLUEPRINT.md) — Locked 2.0 design spec and roadmap
