---
name: spd-stack
description: >-
  Use this skill when working on stack/ or scripts/: OBS portable scene blueprints
  (New_for_32.json, obs-websocket), Streamer.bot C# actions (HubInboundForwarder.cs,
  HubOutboundExecutor.cs, spd-stream-2.0.sb), Speaker.bot presets, Stream Deck silent
  HTTP buttons (buttons.json), setup.ps1 hydration, launch-stream.ps1, or release packaging.
---

# SPD Stream Stack & Automation Scripts (`stack/`, `scripts/`)

Tracked, sanitized blueprints for OBS, Streamer.bot, Speaker.bot, and Stream Deck (`stack/`), plus repo automation scripts (`scripts/`) that hydrate templates into gitignored `runtime/`. See [docs/WIRE_CONTRACT.md](../../docs/WIRE_CONTRACT.md) §2 & §5.

## Scope & Entry-Point File Map

- **Manifest:** `stack/manifest.json` — Portable stack definition/layout manifest.
- **OBS Blueprints (`stack/obs/`):**
  - `New_for_32.json` — Main OBS scene collection template (uses `{{ROOT}}` placeholders).
  - `basic/profiles/SPD/` (`basic.ini`, `recordEncoder.json`, `streamEncoder.json`) — Portable OBS profile & multi-track recording/encoder settings.
  - `plugin_config/obs-websocket/config.json` — OBS WebSocket server config template.
- **Streamer.bot (`stack/streamerbot/`):**
  - `HubInboundForwarder.cs` — Action 1 (`SPD2 - Hub Inbound Forwarder`): forwards Twitch/YouTube events to Hub.
  - `HubOutboundExecutor.cs` — Action 2 (`SPD2 - Hub Outbound Executor`): executes `chat_reply`, `tts_speak`, `poll_create`, `poll_end`, `ping`.
  - `spd-stream-2.0.sb` & `spd-stream-2.0-export.json` — Native SBAE import string and diffable JSON export.
  - `README.md` — Import steps, Trigger/EventType ID table, troubleshooting.
- **Speaker.bot (`stack/speakerbot/`):** `voice_presets.json`, `README.md`.
- **Stream Deck (`stack/streamdeck/`):** `buttons.json` (ready-to-copy endpoint/body catalog for commands, 24 monsters, 7 SFX IDs, profiles, 2x points, spend toggles, 10 debug actions), `README.md`.
- **Portable Media (`stack/assets/`):** Music tracks (`stack/assets/music/*.mp3`) and OBS mask/image assets.
- **Automation Scripts (`scripts/`):**
  - `setup.ps1` — Hydrates `{{ROOT}}` and `{{CASTERLABS_AUTH}}` templates into gitignored `runtime/`.
  - `launch-stream.ps1` — Starts/supervises live stream processes (Hub, Companion, OBS, Streamer.bot, etc.).
  - `restart-hub.ps1` — Cleanly restarts Stream Hub.
  - `migrate_v1.py` — Migrates v1 data into v2 `runtime/data/hub.db`.
  - `package-release.ps1` — Packages distributable release artifacts.

## Wire Contract Slice (`docs/WIRE_CONTRACT.md` §2 & §5)

- **Streamer.bot (`ws://127.0.0.1:5000/ws/streamerbot`):**
  - **Inbound (§2.1):** `hello`, `chat_message`, `donation_event`, `community_event`, `passive_earn_batch`, `stream_lifecycle`, `poll_status`, `poll_update`, `poll_result`.
  - **Outbound (§2.2):** `chat_reply` → `CPH.SendMessage` / `CPH.TwitchReplyToMessage` / `CPH.SendYouTubeMessage`; `tts_speak` → `CPH.TtsSpeak` (Speaker.bot → Speak); `poll_create` / `poll_end`; `ping` → `pong`.
- **Stream Deck (`http://127.0.0.1:5000/api/streamdeck/*`, §5):**
  - Silent `GET /api/streamdeck/state` and `POST` endpoints (`/promo/free`, `/promo/duration`, `/promo/cancel-all`, `/spend/toggle|on|off`, `/profile/{name}`, `/companion/toggle`, `/double-points`, `/sfx`, `/debug/give`, `/debug/{action}`). Returns `{"ok": true, "data": ...}` or `{"ok": false, "error": ...}`.

## Subsystem Invariants & Footguns

- **Zero secrets & zero hardcoded user paths:** Never put machine-specific home paths, OAuth tokens, OBS passwords, or Casterlabs `authorization=` tokens into `stack/` or `scripts/`. Always use `{{ROOT}}` and `{{CASTERLABS_AUTH}}` placeholders; secrets live only in gitignored `runtime/data/secrets.env`.
- **Thin Streamer.bot only:** Zero economy logic, `curl.exe`, PowerShell, temp `*_body.json` files, or UDP `:5100` in Streamer.bot. Keep `SPD Stream Hub` WebSocket Client at index `0` (or set `hubWsClientIndex`).
- **Never wire TikTok into Streamer.bot:** TikTok enters Hub exclusively via `hub/app/bridges/casterlabs_ws.py` (KOI `:8092`).
- **Silent Stream Deck HTTP only:** Never spawn visible PowerShell/`cmd.exe` windows or write `.txt` duration/lock files.
- **Keep `spd-stream-2.0.sb` & `.cs` aligned:** If editing `HubInboundForwarder.cs` or `HubOutboundExecutor.cs`, ensure `spd-stream-2.0.sb` / `spd-stream-2.0-export.json` stay in sync per `stack/streamerbot/README.md`.

## Verify & Restart

- **Hydrate templates after `stack/` edits:** Run `scripts\setup.ps1` so changes propagate into `runtime/`.
- **Stream Deck HTTP smoke test (Hub running):**
  ```powershell
  Invoke-RestMethod -Uri 'http://127.0.0.1:5000/api/streamdeck/state' -Method GET
  ```
- **Streamer.bot verification:** Open each C# sub-action (`HubInboundForwarder.cs`, `HubOutboundExecutor.cs`) in Streamer.bot and click **Compile** to confirm zero compile errors.
- **Migration tests:** `hub\.venv\Scripts\python.exe -m pytest hub\tests\test_migrate_v1.py`
- **What to restart:** Re-import/restart **Streamer.bot** after `.cs`/`.sb` changes; restart **OBS** after `stack/obs/` + `setup.ps1` updates.
