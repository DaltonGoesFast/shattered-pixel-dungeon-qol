# SPD Stream Ecosystem 2.0 — Quickstart & Setup Guide

This guide walks from a clean `git clone` to a verified offline dry-run and live test stream using the portable 2.0 rig.  
For architecture details see [ARCHITECTURE.md](ARCHITECTURE.md); for wire schemas see [WIRE_CONTRACT.md](WIRE_CONTRACT.md).

---

## 1. Prerequisites (Windows x64 Rig)

- **Git** and **PowerShell 5.1+** (Windows 10/11)
- **Python 3.11+** on `PATH` (for Stream Hub `hub/.venv` and `scripts/migrate_v1.py`)
- **Java 21 JDK** (for running or building the Shattered Pixel Dungeon QoL desktop mod)
- **Godot 4** (either `godot4` on `PATH`, `GODOT_EXE` env var, or an exported binary in `companion/build/` — see [companion/AGENTS.md](../companion/AGENTS.md))

---

## 2. Clone & Bootstrap (`scripts/setup.ps1`)

```powershell
git clone <your-repo-url> spd-stream-2.0
cd spd-stream-2.0
.\scripts\setup.ps1
```

What `scripts/setup.ps1` does:
1. Creates the gitignored `runtime/` layout (`runtime/data/`, `runtime/data/logs/`, `runtime/obs-portable/`, `runtime/streamerbot/`, `runtime/speakerbot/`, `runtime/casterlabs/`).
2. Creates `runtime/data/secrets.env` (only if missing — **never overwrites existing secrets**) and `runtime/data/config.json` with default Hub settings.
3. Reads `stack/manifest.json` and automatically downloads & extracts **OBS Studio 32.2.2 Portable** plus auto-downloadable OBS plugins (**Aitum Multistream**, **Vertical Canvas**, **Source Clone**).
4. Prints `[MANUAL]` download instructions for apps/plugins whose sites block automated downloads (**jrDockie**, **Stream Deck for OBS Studio**, **Streamer.bot**, **Speaker.bot**, **Casterlabs Caffeinated**).
5. Writes `runtime/obs-portable/portable_mode.txt` and hydrates `stack/obs/` templates into `runtime/obs-portable/config/obs-studio/` (replacing `{{ROOT}}`, `{{CASTERLABS_AUTH}}`, and `{{OBS_WS_PASSWORD}}`).
6. Creates `hub/.venv` and installs `hub/requirements.txt`.

Useful `setup.ps1` flags:
- `.\scripts\setup.ps1 -HydrateOnly` — Re-hydrate `stack/obs/` templates after editing `runtime/data/secrets.env` or running `migrate_v1.py` (skips downloads and venv creation).
- `.\scripts\setup.ps1 -SkipDownloads` — Skip manifest downloads while still creating venv & hydrating templates.
- `.\scripts\setup.ps1 -SkipPython` — Skip `hub/.venv` creation/pip install.
- `.\scripts\setup.ps1 -ForceConfig` — Reset `runtime/data/config.json` to defaults (never touches `secrets.env`).

---

## 3. Configure Secrets (`runtime/data/secrets.env`) & Portable Apps

### 3.1 Fill `runtime/data/secrets.env`

Open `runtime/data/secrets.env` (gitignored) and fill in your credentials:

```dotenv
# OBS WebSocket v5 (127.0.0.1:4455)
OBS_WS_PASSWORD=your_obs_ws_password

# Casterlabs Caffeinated KOI WebSocket (TikTok chat, gifts, follows, viewers)
# Paste full Caffeinated widget URL OR fill the individual fields:
CASTERLABS_WIDGET_URL=
CASTERLABS_PLUGIN_ID=
CASTERLABS_WIDGET_ID=
CASTERLABS_AUTH=
CASTERLABS_PORT=8092

# Twitch Helix API (Viewer Counts)
TWITCH_CLIENT_ID=
TWITCH_CLIENT_SECRET=
TWITCH_CHANNEL=

# YouTube Data API v3 (Viewer Counts)
YOUTUBE_API_KEY=
YOUTUBE_CHANNEL_ID=

# Play Along Relay
PLAY_ALONG_TOKEN=
```

After saving `secrets.env`, re-hydrate OBS templates so `{{OBS_WS_PASSWORD}}` and `{{CASTERLABS_AUTH}}` are applied:

```powershell
.\scripts\setup.ps1 -HydrateOnly
```

### 3.2 Complete Manual Portable App Setup

1. **OBS Plugins (`runtime/obs-portable/`):** Follow the `[MANUAL]` links printed by `setup.ps1` (from `stack/manifest.json`) to install **jrDockie** into `runtime/obs-portable/` and install the **Stream Deck (for OBS Studio)** plugin in the Elgato Stream Deck app.
2. **Streamer.bot (`runtime/streamerbot/`):** Extract Streamer.bot into `runtime/streamerbot/`, then follow [stack/streamerbot/README.md](../stack/streamerbot/README.md) to import `stack/streamerbot/spd-stream-2.0.sb` and compile both C# actions (`SPD2 - Hub Inbound Forwarder` and `SPD2 - Hub Outbound Executor`).
3. **Speaker.bot (`runtime/speakerbot/`):** Extract Speaker.bot into `runtime/speakerbot/`, enable its WebSocket server on `127.0.0.1:7580`, and configure voice aliases (`Default`, `Alert`, `TikTok`, `Promo`, `Milestone`) per [stack/speakerbot/README.md](../stack/speakerbot/README.md).
4. **Casterlabs Caffeinated (`runtime/casterlabs/`):** Place or install Casterlabs Caffeinated and ensure your widget URL / auth token matches `runtime/data/secrets.env`.
5. **Stream Deck:** Configure silent HTTP buttons using [stack/streamdeck/README.md](../stack/streamdeck/README.md) and [stack/streamdeck/buttons.json](../stack/streamdeck/buttons.json).

---

## 4. Optional: One-Time Migration from v1 (`scripts/migrate_v1.py`)

If you are migrating an existing v1 rig, `scripts/migrate_v1.py` reads your v1 checkout and OBS 32.2.2 folder **strictly read-only** and imports:
- Viewer balances, economy config, monthly earnings, Bestiary state, counters, Companion settings (`Lastest UI/` + optional Godot `user://companion_settings.cfg`), and OBS UI rules → **`runtime/data/hub.db`**
- External stream masks/music → **`stack/assets/`** and SFX → **`companion/assets/sounds/`**
- Sanitized OBS scenes/profile (stripping `service.json`, auth tokens, and machine paths into `{{ROOT}}` / `{{CASTERLABS_AUTH}}`) → **`stack/obs/`**

Always run a `--dry-run` first:

```powershell
hub\.venv\Scripts\python.exe scripts\migrate_v1.py --dry-run
```

If paths differ from the auto-detected sibling folder / default OBS folder, pass explicit overrides:

```powershell
hub\.venv\Scripts\python.exe scripts\migrate_v1.py `
  --v1-root "..\shattered-pixel-dungeon-qol" `
  --obs-config-dir "<path-to-v1-obs>\config\obs-studio" `
  --dry-run
```

Run the live migration (omit `--dry-run`), confirm `OBS leak audit : PASS (0 leaks)`, and then re-hydrate `runtime/obs-portable/`:

```powershell
hub\.venv\Scripts\python.exe scripts\migrate_v1.py
.\scripts\setup.ps1 -HydrateOnly
```

Useful flags: `--skip-db`, `--skip-assets`, `--skip-obs`, `--assets-root <dir>`, `--sounds-sources <dir>`, `--godot-userdata-dir <dir>`, `--json`.

---

## 5. Launch & Dry-Run (`scripts/launch-stream.ps1`)

Preview all resolved paths and launch order without starting any processes:

```powershell
.\scripts\launch-stream.ps1 -DryRun
```

Start the full portable rig (Hub + Watchdog → Godot Companion → OBS Portable → Streamer.bot → Speaker.bot → Casterlabs):

```powershell
.\scripts\launch-stream.ps1
```

Targeted launch flags:
- `-HubOnly` — Start only Stream Hub + watchdog (for offline testing or headless work)
- `-NoObs` / `-NoCompanion` / `-NoBots` — Skip individual groups
- `-GodotExe <path>` — Explicit path to Godot 4 executable

Start the desktop game mod (`Settings → Streaming` enabled, WebSocket server on `127.0.0.1:5001`):

```powershell
.\gradlew.bat desktop:debug
```

*(For release JAR / Windows `.exe` / Android APK packaging, see [RELEASE.md](RELEASE.md).)*

---

## 6. Offline Verification (`/points-config` Simulator + `pytest`)

1. Open **`http://127.0.0.1:5000/points-config`** in a browser.
2. Check the top status pills (`Game`, `OBS`, `Streamer.bot`, `Casterlabs`, `Companion: N`) and tabs:
   - **Economy & Costs** — Adjust earn rate, caps, command costs, and all 24 monster costs.
   - **Viewers** — Search balances across Twitch/YouTube/TikTok and apply manual deltas.
   - **Promos & Earnings** — Trigger free promos, 2× points, monthly goal/manual earnings.
   - **Bestiary & Counters** — Inspect Bestiary level/XP, Sprint/Heat, `total_fard`, `nine_challenge_deaths`, and hero-name poll.
   - **Companion & OBS** — Switch/edit Companion profiles live (syncs with Godot **F2**).
   - **Live Inspector** — Streams real-time WS frames from `/ws/inspector`.
   - **Event Simulator** — Inject offline events into `POST /api/debug/simulate` without live chat or a running game:
     - **Twitch/YouTube chat command:** `source="streamerbot"`, `event_type="chat_message"`, `payload={"platform":"twitch","username":"TestViewer","message":"!spawn rat"}`, `mock_game_result={"success":true,"monster":"rat"}`
     - **TikTok gift:** `source="casterlabs"`, `event_type="koi_gift"`, `payload={"sender":{"displayname":"TikTokFan"},"donations":[{"name":"Rose","amount":100,"currency":"TIKTOK_COINS","count":1}]}`
     - **Stream Deck promo:** `source="streamdeck"`, `event_type="promo_free"`, `payload={"cost_key":"cost_per_monster.rat","minutes":5}`
3. Run the automated Hub test suite anytime:

```powershell
hub\.venv\Scripts\python.exe -m pytest hub/tests -v
```

---

## 7. Live Test Stream Checklist

1. **Stream Hub** running via `.\scripts\launch-stream.ps1` (`GET http://127.0.0.1:5000/health` returns `"ok": true`).
2. **Godot Companion** connected (`Companion: 1` pill green); press **F3** to verify connection indicators, **F2** to verify audio output device & volume, and **F4** to toggle the Vertical (1080×1920) window if needed.
3. **OBS Studio 32.2.2 Portable** connected (`OBS` pill green), scene collection `New_for_32` and profile `SPD` loaded, stream key configured locally inside `runtime/obs-portable/` (never in `stack/obs/`).
4. **Streamer.bot** connected (`Streamer.bot` pill green) and **Speaker.bot** connected inside Streamer.bot (`127.0.0.1:7580`).
5. **Casterlabs Caffeinated** running if streaming to TikTok (`Casterlabs` pill green when widget socket is active).
6. **Game Mod** running with **Settings → Streaming** enabled (`Game` pill green).
7. Smoke-test in chat or Simulator: `!points`, `!fard`, `!summon rat`, `!spawn rat`, plus one Stream Deck HTTP button (`GET http://127.0.0.1:5000/api/streamdeck/state`).
