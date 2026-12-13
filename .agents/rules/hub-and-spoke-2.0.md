# SPD Stream 2.0 — Hub-and-Spoke Guardrails

Always follow [docs/V2_BLUEPRINT.md](docs/V2_BLUEPRINT.md) and [docs/WIRE_CONTRACT.md](docs/WIRE_CONTRACT.md):

1. **No UDP**: Never add UDP listeners or broadcasts (v1 port 5100 is permanently retired).
2. **No file bridges**: Never pass live state via `.txt`, `.jsonl`, `*_body.json`, `spend_disabled.txt`, `spawn_result.txt`, or `.lock` files. Persist state in Hub SQLite (`runtime/data/hub.db`) and broadcast live events over WebSockets.
3. **No hardcoded user paths**: Never write `C:\Users\...` or machine-specific paths into tracked files. Use repo-relative paths or `{{ROOT}}` placeholders in `stack/` templates hydrated by `scripts/setup.ps1`.
4. **No secrets in Git**: Never commit API keys, OAuth tokens, OBS passwords, Casterlabs `authorization=` tokens, or signing keystores. Store all credentials in gitignored `runtime/data/secrets.env` and use `{{CASTERLABS_AUTH}}` placeholders in tracked templates.
5. **Single wire per spoke**:
   - `companion/` (Godot) talks **only** to `ws://127.0.0.1:5000/ws/companion` via `hub_client.gd`.
   - `stack/streamerbot/` talks **only** to `ws://127.0.0.1:5000/ws/streamerbot` + native Speaker.bot Speak.
   - `hub/app/bridges/casterlabs_ws.py` consumes `KOI_STATICS` + **TikTok-only** KOI events (never Twitch/YouTube chat/donations).
   - `stack/streamdeck/` uses silent HTTP calls to `/api/streamdeck/*`.
6. **Audio & TTS**: All SFX live in `companion/assets/sounds/` and play via Godot `CompanionAudio` on Hub `play_sfx`. All TTS flows Hub `tts_speak` → Streamer.bot → Speaker.bot.
7. **Contract first**: Update `docs/WIRE_CONTRACT.md` whenever any WebSocket payload or `/api/streamdeck/*` endpoint changes.
8. **v1 read-only**: Never modify files outside `spd-stream-2.0`.
