# SPD Stream Ecosystem 2.0 — Agent Guardrails (`AGENTS.md`)

This repository (`spd-stream-2.0`) is the unified 2.0 monorepo for **Shattered Pixel Dungeon QoL** and its live streaming stack.  
Before modifying any cross-component contract, read:
- [docs/V2_BLUEPRINT.md](docs/V2_BLUEPRINT.md) — Locked architectural decisions and phased roadmap
- [docs/WIRE_CONTRACT.md](docs/WIRE_CONTRACT.md) — Exact JSON schemas for every WebSocket and HTTP interface

---

## 1. Non-Negotiable Architecture Rules (Hub-and-Spoke)

Every live component connects to **Stream Hub (`hub/`, FastAPI + SQLite on `127.0.0.1:5000`)** over a single clean transport. Do **NOT** re-introduce v1 sprawl:

1. **NO UDP bridges** — Do not bind, send, or listen on UDP sockets (v1 port `5100` is permanently dead).
2. **NO file bridges or lock-file polling** — Do not exchange live state via `.txt`, `.jsonl`, `*_body.json`, `spend_disabled.txt`, `spawn_result.txt`, or `.lock` files. All persistent state lives in `runtime/data/hub.db` (SQLite); all live updates travel over WebSockets.
3. **NO hardcoded machine/user paths** — Never hardcode `C:\Users\...`, `%APPDATA%`, or absolute install paths in tracked code, scripts, OBS blueprints, or Godot configs. Resolve paths relative to repo root (`{{ROOT}}` in `stack/obs/` templates, hydrated into `runtime/` by `scripts/setup.ps1`).
4. **NO secrets in Git** — Never commit API keys, OAuth tokens, OBS WebSocket passwords, Casterlabs `authorization=` tokens, Play Along tokens, or Android keystores. All secrets live exclusively in gitignored `runtime/data/secrets.env` (using `{{CASTERLABS_AUTH}}` placeholders in tracked templates).
5. **Single wire per spoke** —
   - **Godot Companion (`companion/`)**: Speaks **only** to `ws://127.0.0.1:5000/ws/companion` via `hub_client.gd`. Never add direct Game WS, OBS WS, Twitch/YouTube HTTP, Casterlabs WS, or HTTP polling back into Godot.
   - **Streamer.bot (`stack/streamerbot/`)**: Thin 2-action WS pipe to `ws://127.0.0.1:5000/ws/streamerbot` + native **Speaker.bot → Speak**. Never add economy logic, `curl.exe`, or temp body files to Streamer.bot.
   - **Casterlabs KOI (`hub/app/bridges/casterlabs_ws.py`)**: Consumes `KOI_STATICS` viewer counts + **TikTok-only** `CHAT`/`DONATION`/`FOLLOW` events. Never process Twitch/YouTube chat or donations from KOI (prevents double-counting with Streamer.bot).
   - **Stream Deck (`stack/streamdeck/`)**: Silent HTTP calls to `http://127.0.0.1:5000/api/streamdeck/*`. Never spawn visible PowerShell/cmd windows or write duration text files.
6. **Audio & TTS ownership** — All stream SFX (`!fard`, `!summon`, shatter, alerts) live in `companion/assets/sounds/` and play via Godot `CompanionAudio` on Hub `play_sfx` messages. All TTS is driven by Hub `tts_speak` → Streamer.bot → Speaker.bot.
7. **Companion settings single source of truth** — Hub SQLite (`companion_profiles`) owns Companion settings and profiles. Both Godot **F2** and `/points-config` edit live over WebSocket (`settings_update` / `settings_sync`).
8. **Exact wire contract adherence** — Any new or changed WS message or `/api/streamdeck/*` endpoint MUST update [docs/WIRE_CONTRACT.md](docs/WIRE_CONTRACT.md) in the same change.
9. **Respect v1 read-only boundary** — Never modify files outside this repository (especially any sibling v1 checkout).

---

## 2. Monorepo Map

| Path | Ownership |
|---|---|
| `core/`, `desktop/`, `android/`, `ios/`, `SPD-classes/` | Java Game Mod (keep `SPD-classes/` untouched for clean `upstream` SPD merges; Game WS `:5001` in `desktop/.../StreamingServer.java`) |
| `hub/` | FastAPI + `aiosqlite` Stream Hub (`app/services/`, `app/bridges/`, `app/routes/`, `web/`, `tests/`) |
| `companion/` | Godot 4 Companion (Main 1920×1080 + Vertical 1080×1920 + `CompanionAudio`, single `hub_client.gd`) |
| `relay/` | Play Along Relay server |
| `stack/` | Tracked, sanitized blueprints & portable media (`obs/`, `assets/`, `streamerbot/`, `speakerbot/`, `streamdeck/`, `manifest.json`) — **ZERO secrets** |
| `scripts/` | Repo automation (`setup.ps1`, `migrate_v1.py`, `launch-stream.ps1`, `package-release.ps1`) |
| `tools/vod/` | Post-stream VOD transcription / Gemini / DaVinci Resolve pipeline |
| `docs/` | Living architecture, wire contract, and Java mod build/design docs |
| `runtime/` | **GITIGNORED** local state (`data/hub.db`, `data/config.json`, `data/secrets.env`, `obs-portable/`, `streamerbot/`, `speakerbot/`, `casterlabs/`) |

---

## 3. Agent Workflow & Verification Habits

- **Classify before non-trivial edits:** `explore | plan | build | live-fix | balance | upstream`.
- **Gatekeeping:**
  - If the user asks to plan/explore only, do not edit files.
  - If a request spans 2+ subsystems (`core/desktop`, `hub/`, `companion/`, `stack/`) without an explicit "build now" / phase instruction, propose a concise phased plan first.
  - If the user is live / needs a hotfix: minimal diff only, zero refactors, zero drive-by doc rewrites.
- **Scope fence:** State which subsystems you will touch before editing; stay inside that fence.
- **Git safety:** Never commit or push unless explicitly asked. Preserve `upstream` (`00-Evan/shattered-pixel-dungeon.git`) compatibility when touching Java mod files.
- **Closeout checklist:** End build/fix responses with:
  1. Files touched
  2. Verification run (e.g. `pytest`, Gradle compile, Godot check)
  3. What to restart (Game / Stream Hub / Godot Companion / Streamer.bot / OBS)
  4. Cross-system contract risks if any
