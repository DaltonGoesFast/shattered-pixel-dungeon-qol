# SPD Stream Ecosystem 2.0 — Play Along & Relay Guide

**Play Along Mode** lets viewers race alongside the streamer's live *Shattered Pixel Dungeon* run on the same seed, challenges, and Run Pacts — complete with live player ghosts, tombstones, Spirit Cam spectating, Soul Pact wipes, and boss-checkpoint catch-up.

---

## 1. Architecture & Components

```mermaid
flowchart LR
    Host["Host Game Mod (Desktop)<br/>PlayAlongService + PlayAlongRelayHost"] <-->|"Outbound WS /host/&lt;room&gt;<br/>Multiplexed Frames"| Relay["Play Along Relay<br/>relay/playalong_relay.py<br/>127.0.0.1:8765 (TLS via proxy)"]
    Racers["Viewer Racers &amp; Spectators<br/>(Desktop &amp; Android)"] <-->|"WS /join/&lt;code&gt;<br/>Raw PlayAlongProtocol JSON"| Relay
    Racers -.->|"Direct Fallback<br/>host:port (5002-5020)"| Host
    Hub["Stream Hub (127.0.0.1:5000)<br/>hub.db: play_along_catchup"] <-->|"Game WS :5001<br/>catchup_* commands"| Host
```

- **Relay Server (`relay/playalong_relay.py`):** Stateless WebSocket multiplexer binding `127.0.0.1:8765` by default (behind Cloudflare Tunnel or a reverse proxy for public `wss://` TLS). See [relay/README.md](../relay/README.md) for wire frames and systemd deployment.
- **Game Mod (`core/.../playalong/`):** `PlayAlongConfig.java` and `SPDSettings.java` resolve relay URL, default reserved room, auth token, direct fallback address, host name, and Hub URL with **neutral defaults** (zero hardcoded personal hostnames, room names, or tokens).
- **Stream Hub (`hub/`):** Pushes live `play_along_catchup_config` updates over Game WS (`:5001`), exposes `catchup_describe` / `catchup_catalog` / `catchup_validate` (see [WIRE_CONTRACT.md](WIRE_CONTRACT.md) §4.1), and answers `!catchup` in chat.

---

## 2. Relay Server Configuration (`relay/`)

Configuration precedence is: **CLI flag > process environment variable > `runtime/data/secrets.env` > neutral default**.

### Primary Environment Variables & Defaults

| CLI Flag | Primary Env Var | Legacy Alias(es) | Default | Description |
|---|---|---|---|---|
| `--secrets-file` | `PLAY_ALONG_SECRETS_FILE` | — | `<repo>/runtime/data/secrets.env` | `.env` fallback file |
| `--host` | `PLAY_ALONG_HOST` | `PLAYALONG_RELAY_HOST` | `127.0.0.1` | Bind address |
| `--port` | `PLAY_ALONG_PORT` | `PLAYALONG_RELAY_PORT` | `8765` | Bind port |
| `--reserved-room` | `PLAY_ALONG_RESERVED_ROOM` | `PLAYALONG_RESERVED_ROOM` | `official` | Reserved public room slug |
| `--token` | `PLAY_ALONG_TOKEN` | `PLAYALONG_HOST_TOKEN`, `PLAYALONG_TOKEN` | `""` | Secret token required to claim `/host/<reserved_room>` (empty disables reserved room with WS close `1011`) |
| `--max-players` | `PLAY_ALONG_MAX_PLAYERS` | `PLAYALONG_MAX_PLAYERS` | `80` | Max concurrent players per room |
| `--max-message-bytes` | `PLAY_ALONG_MAX_MESSAGE_BYTES` | `PLAYALONG_MAX_MESSAGE_BYTES` | `8388608` | Max host WebSocket frame bytes (8 MiB) |
| `--max-player-bytes` | `PLAY_ALONG_MAX_PLAYER_BYTES` | `PLAYALONG_MAX_PLAYER_BYTES` | `4096` | Max player WebSocket frame bytes |
| `--player-msg-rate` | `PLAY_ALONG_PLAYER_MSG_RATE` | `PLAYALONG_PLAYER_MSG_RATE` | `30` | Forwarded frames/sec per player (burst = `2 × rate`) |
| `--reclaim-grace` | `PLAY_ALONG_RECLAIM_GRACE` | `PLAYALONG_RECLAIM_GRACE` | `120.0` | Seconds a room/code stays reserved after host drop |
| `--empty-grace` | `PLAY_ALONG_EMPTY_GRACE` | `PLAYALONG_EMPTY_GRACE` | `30.0` | Seconds before an empty non-reserved dropped room closes |
| `--auth-timeout` | `PLAY_ALONG_AUTH_TIMEOUT` | `PLAYALONG_AUTH_TIMEOUT` | `5.0` | Seconds host has to send `{"t":"auth","d":"..."}` |

Additional tuning flags (`--ping-interval`, `--ping-timeout`, `--rate-limit`, `--rate-window`, `--rooms-cache-seconds`, `--rooms-http-rate-limit`, `--rooms-http-rate-window`, `--meta-min-interval`, `--meta-max-bytes`) are documented in [relay/README.md](../relay/README.md).

### Running & Testing the Relay

```powershell
# 1. Set PLAY_ALONG_TOKEN in runtime/data/secrets.env (or process env)
# 2. Run locally from repo root
hub\.venv\Scripts\python.exe relay\playalong_relay.py --host 127.0.0.1 --port 8765

# Verify health and live public rooms
Invoke-RestMethod http://127.0.0.1:8765/health
Invoke-RestMethod http://127.0.0.1:8765/rooms

# Run relay unit/integration tests
hub\.venv\Scripts\python.exe -m pytest relay/test_playalong_relay.py -v
```

For Linux `systemd` hosting (`/opt/spd-playalong-relay` and `/etc/spd-playalong-relay.env` via `relay/playalong-relay.service`) and Cloudflare Tunnel TLS termination, see [relay/README.md](../relay/README.md).

---

## 3. Game Mod Configuration (`PlayAlongConfig.java` & `SPDSettings.java`)

Resolution order in `PlayAlongConfig`: **saved in-game `SPDSettings` > process environment > `runtime/data/secrets.env` > `runtime/data/config.json` > neutral default**.

| Setting | `SPDSettings` Key | Env / `secrets.env` / `config.json` Keys | Neutral Default |
|---|---|---|---|
| **Relay URL** | `play_along_relay_url` | `PLAY_ALONG_RELAY_URL`, `PLAYALONG_RELAY_URL`, `play_along_relay_url` (or `PLAY_ALONG_HOST` + `PLAY_ALONG_PORT`) | `ws://127.0.0.1:8765` |
| **Default Reserved Room** | `play_along_default_room` | `PLAY_ALONG_DEFAULT_ROOM`, `PLAY_ALONG_RESERVED_ROOM`, `PLAYALONG_RESERVED_ROOM`, `play_along_default_room`, `play_along_reserved_room` | `official` |
| **Host Auth Token** | `play_along_relay_token` | `PLAY_ALONG_TOKEN`, `PLAYALONG_TOKEN`, `PLAYALONG_HOST_TOKEN`, `PLAY_ALONG_RELAY_TOKEN`, `play_along_token` | `""` *(read from `runtime/data/secrets.env`)* |
| **Direct Fallback Address** | `play_along_address` / `play_along_port` | `PLAY_ALONG_ADDRESS`, `PLAYALONG_ADDRESS`, `play_along_address` (port clamped `5002–5020`) | `127.0.0.1:5005` |
| **Host Display Name** | `play_along_username` | `PLAY_ALONG_HOST_NAME`, `PLAYALONG_HOST_NAME`, `play_along_host_name` | `Host` |
| **Hub Base URL** | — | `SPD_HUB_URL`, `HUB_URL`, `hub_url` (or `host` + `port` in `runtime/data/config.json`) | `http://127.0.0.1:5000` |

> [!IMPORTANT]
> Keep `PLAY_ALONG_TOKEN` exclusively in gitignored `runtime/data/secrets.env` (or an environment variable) when running locally, or enter it only in your local game settings — never commit tokens into tracked files.

---

## 4. Room Modes & Gameplay Rules

In the desktop game (**Settings → Connectivity**):

1. **Reserved Stream Room (default `official`):**
   - Set **Relay URL** (or leave blank for default `ws://127.0.0.1:8765`, or configure `PLAY_ALONG_RELAY_URL`), leave **Public room name** (`play_along_relay_room_name`) empty, and configure **`PLAY_ALONG_TOKEN`** (matching the relay).
   - Host dials `/host/<default_room>` and authenticates within `5s`.
   - `GET /rooms` flags it `"official": true`, and viewers can join in one click from the title screen's Play Along button via the relay (manual direct `host:port` stays available under **Settings → Connectivity → Advanced…** for LAN/port-forward hosting, with no automatic offline fallback).
2. **Custom Public Room:**
   - Enter a custom slug (`[a-z][a-z0-9_-]{2,23}`, excluding reserved/blocked names such as `host`, `streamer`, `official`, `admin`, `moderator`, `mod`, `staff`, `system`, `server`, `playalong`, `spd`) plus your own host secret.
   - Listed on `GET /rooms`; protected by the `120s` (`PLAY_ALONG_RECLAIM_GRACE`) reclaim window if the host disconnects.
3. **Private 4-Character Room Code:**
   - Leave both **Public room name** and **Host secret** empty.
   - Relay assigns a random 4-character code (excluding `0`, `O`, `1`, `I`) and a private reclaim secret `"k"`. Private rooms never appear in `GET /rooms`; players join via **Join with room code**.

### Shared Run Rules & Soul Pact

- **Pre-run Lobby:** Hosts can open a Play Along lobby where racers vote on mode/challenges/Run Pacts and choose their hero class before launch.
- **Ghosts & Tombstones:** Racers see live ghost positions (`play_along_ghost_opacity` `1–10`) and up to `40` (`MAX_WIRE_TOMBSTONES`) player tombstones.
- **Soul Pact:** If the host dies during a Play Along run, `HostWipeDoom` / `CommunityWipeDoom` triggers a synchronized wipe for active racers.

---

## 5. Catch-Up System & Play Along Rewards

### Boss-Checkpoint Catch-Up (`PlayAlongCatchup`)

Viewers who join a live run after the host has already defeated a region boss start on that next region's opening floor (or mirror the host's floor during an Amulet ascent) with a scrambled copy of the host's kit (preserving upgrade levels and stack sizes while rerolling item types) and sealed upstairs (`PlayAlongAscent.sealsUpward`) so they cannot backtrack into cleared regions.

Default checkpoint presets in `DEFAULT_ECONOMY_CONFIG["play_along_catchup"]` (`hub/app/db.py` & `PlayAlongCatchup.java`):

| Cleared Boss | `spawn_floor` | Hero `level` | `str` | `sou` | `weapon_tier` / `armor_tier` |
|---|---|---|---|---|---|
| **Goo** (`goo`) | `6` | `7` | `13` | `2` | `2 / 2` |
| **Tengu** (`tengu`) | `11` | `12` | `15` | `2` | `3 / 3` |
| **DM-300** (`dm300`) | `16` | `17` | `17` | `2` | `4 / 4` |
| **Dwarf King** (`king`) | `21` | `22` | `19` | `3` | `5 / 5` |

Global catch-up flags:
- `enabled`: `true`
- `exp_rewards_after_first_floor`: `true` (kill-EXP rewards unlock after descending past the spawn floor)
- `once_per_session`: `true`
- `allow_artifacts`: `false`
- `all_regions_bonus_items`: `""` (plus optional per-boss `bonus_items`)

Viewers can check the live catch-up checkpoint anytime in chat with **`!catchup`**, and edits pushed via Stream Hub (`/api/admin/economy` → `play_along_catchup_config`) are validated with `catchup_catalog` / `catchup_validate` over Game WS `:5001`.

### Play Along Donor Point Rewards (`play_along_rewards`)

Configured in `DEFAULT_ECONOMY_CONFIG["play_along_rewards"]` (`hub/app/db.py`):
- **Boss clear bonuses:** Goo `100`, Tengu `150`, DM-300 `300`, Dwarf King `500`, Yog-Dzewa `700` donor pts
- **Victory bonus:** `50` donor pts (`victory_donor_pts`)
- **Kill EXP conversion:** `1.0` donor pt per kill EXP (`kill_rewards_enabled: true`)
