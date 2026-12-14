# Play Along Room-Code Relay

Streamers host Play Along by dialing **out** to this process. Players connect to a TLS-terminated relay endpoint (for example `wss://playalong.example.com` on port 443). The relay binds `127.0.0.1:8765` by default and speaks plain WebSocket; a reverse proxy such as Cloudflare Tunnel terminates TLS.

Broadcasters can claim the configured **reserved room** (default `official`) using `PLAY_ALONG_TOKEN`, or claim any **custom public name** (for example `mychannel`) with their own host secret, or leave the room name empty for a random 4-character private code (no `0`, `O`, `1`, or `I`). Players join with the name, the code, or a full `wss://.../join/...` URL via **Join with room code**.

## Protocol

Player sockets (`/join/<CODE>`) carry the normal Play Along JSON (`status_ping`, `join`, `player_state`, ...). The relay does not inspect or wrap those messages.

The host socket uses a multiplexing envelope:

| Direction | Frame |
| --- | --- |
| Relay → host | `{"t":"room","c":"","d":"K7MQ"}` or `"official"` |
| Relay → host | `{"t":"open","c":"<id>"}` when a player connects |
| Relay → host | `{"t":"msg","c":"<id>","d":"<raw player text>"}` |
| Relay → host | `{"t":"close","c":"<id>"}` when a player leaves |
| Host → relay | `{"t":"msg","c":"<id>","d":"<raw text for that player>"}` |
| Host → relay | `{"t":"close","c":"<id>"}` to drop a player |

`d` is a JSON string, so the player text is forwarded unchanged.

A private room frame also includes `"k"`, a reclaim secret only the host sees. If that host socket drops, the relay keeps the code for `reclaim_grace` (default `120` seconds). The host redials `/host/<CODE>`, sends `{"t":"auth","d":"<k>"}`, and gets the same code back. During that window, players who retry `/join/<CODE>` are closed with code `1013` ("host reconnecting") and no `join_error`, so the game keeps retrying instead of ending the run. A wrong secret does not take the room. After the window, the code is free and a new `/host` connection gets a new code.

### Reserved room (default: `official`)

1. Host connects to `/host/<reserved_room>` (default `/host/official`).
2. Host sends `{"t":"auth","d":"<token>"}` within `auth_timeout` (default `5` seconds).
3. The token must match `PLAY_ALONG_TOKEN` on the server. It is never logged. If `PLAY_ALONG_TOKEN` is empty, `/host/<reserved_room>` closes with `1011` (`reserved room disabled`).
4. A matching token replaces the previous holder (reconnect after a crash). A bad token is closed with `4001` and does not kick the live host.

### Custom public names

Slug `[a-z][a-z0-9_-]{2,23}`, excluding the configured reserved room and blocked lookalikes (`host`, `streamer`, `official`, `admin`, `moderator`, `mod`, `staff`, `system`, `server`, `playalong`, `spd`):

1. Host connects to `/host/<name>` and sends `{"t":"auth","d":"<secret>"}`.
2. The secret binds that name while the host is live and for `reclaim_grace` (default `120` seconds) after disconnect.
3. Matching secret takes over / reclaims; wrong secret closes with `4001` and does not kick the live host. After the window the name is free for a new secret.
4. Joiners use `/join/<name>` with no secret. While the name is held offline, joins get `1013` ("host reconnecting").

### Host meta & `GET /rooms`

Host meta (optional lobby fields) on the host link:

```json
{"t":"meta","d":{"displayName":"MyChannel","version":"...","protocolVersion":2,"hostDepth":7,"inDungeon":true}}
```

Allowed keys only; `official` from the host is ignored. Display names are length-capped, control-stripped, and blocklist-filtered. Meta updates are rate-limited and size-capped.

`GET /rooms` returns a JSON array of **live public rooms** (named + reserved). Private codes are never listed. The relay alone sets `"official": true` for the token-held reserved room. The list is cached (`PLAY_ALONG_ROOMS_CACHE_SECONDS`, default `4.0`s) and rate-limited per IP — game clients should poll every **10–15 seconds**.

A room stays in the list and accepts name or code joins for as long as the host socket is open, including after every player leaves. `empty_grace` (default `30.0`s, `PLAY_ALONG_EMPTY_GRACE`) only closes a non-reserved room whose host has already dropped. The reserved room is exempt.

`GET /health` returns plain text `ok`. Behind Cloudflare or a reverse proxy, the client IP is read from `CF-Connecting-IP` or `X-Forwarded-For`.

## Configuration (CLI flags, Env Vars, & `secrets.env`)

Configuration precedence is:

1. **CLI flag** (highest)
2. **Process environment variable**
3. **`secrets.env` fallback** (`runtime/data/secrets.env` relative to repo root, or `--secrets-file` / `PLAY_ALONG_SECRETS_FILE`)
4. **Neutral default**

| CLI Flag | Primary Env Var | Legacy Alias(es) | Default | Description |
| --- | --- | --- | --- | --- |
| `--secrets-file` | `PLAY_ALONG_SECRETS_FILE` | — | `<repo>/runtime/data/secrets.env` | `.env` fallback file |
| `--host` | `PLAY_ALONG_HOST` | `PLAYALONG_RELAY_HOST` | `127.0.0.1` | Bind address |
| `--port` | `PLAY_ALONG_PORT` | `PLAYALONG_RELAY_PORT` | `8765` | Bind port |
| `--reserved-room` | `PLAY_ALONG_RESERVED_ROOM` | `PLAYALONG_RESERVED_ROOM` | `official` | Reserved public room slug |
| `--token` | `PLAY_ALONG_TOKEN` | `PLAYALONG_HOST_TOKEN`, `PLAYALONG_TOKEN` | `""` | Secret token for the reserved room |
| `--max-players` | `PLAY_ALONG_MAX_PLAYERS` | `PLAYALONG_MAX_PLAYERS` | `80` | Max concurrent players per room |
| `--max-message-bytes` | `PLAY_ALONG_MAX_MESSAGE_BYTES` | `PLAYALONG_MAX_MESSAGE_BYTES` | `8388608` | Max host WebSocket frame bytes (8 MiB) |
| `--max-player-bytes` | `PLAY_ALONG_MAX_PLAYER_BYTES` | `PLAYALONG_MAX_PLAYER_BYTES` | `4096` | Max player WebSocket frame bytes |
| `--player-msg-rate` | `PLAY_ALONG_PLAYER_MSG_RATE` | `PLAYALONG_PLAYER_MSG_RATE` | `30` | Forwarded frames/sec per player (burst = `2 * rate`) |
| `--ping-interval` | `PLAY_ALONG_PING_INTERVAL` | `PLAYALONG_PING_INTERVAL` | `20.0` | WebSocket ping interval (seconds) |
| `--ping-timeout` | `PLAY_ALONG_PING_TIMEOUT` | `PLAYALONG_PING_TIMEOUT` | `20.0` | WebSocket ping timeout (seconds) |
| `--reclaim-grace` | `PLAY_ALONG_RECLAIM_GRACE` | `PLAYALONG_RECLAIM_GRACE` | `120.0` | Reclaim window after host drop (seconds) |
| `--empty-grace` | `PLAY_ALONG_EMPTY_GRACE` | `PLAYALONG_EMPTY_GRACE` | `30.0` | Empty non-reserved room grace after host drop (seconds) |
| `--rate-limit` | `PLAY_ALONG_RATE_LIMIT` | `PLAYALONG_RATE_LIMIT` | `40` | New WS connections per IP per window |
| `--rate-window` | `PLAY_ALONG_RATE_WINDOW` | `PLAYALONG_RATE_WINDOW` | `30.0` | WS connection rate-limit window (seconds) |
| `--auth-timeout` | `PLAY_ALONG_AUTH_TIMEOUT` | `PLAYALONG_AUTH_TIMEOUT` | `5.0` | Host auth frame deadline (seconds) |
| `--rooms-cache-seconds` | `PLAY_ALONG_ROOMS_CACHE_SECONDS` | — | `4.0` | `GET /rooms` cache TTL (seconds) |
| `--rooms-http-rate-limit` | `PLAY_ALONG_ROOMS_HTTP_RATE_LIMIT` | — | `30` | `GET /rooms` requests per IP per window |
| `--rooms-http-rate-window` | `PLAY_ALONG_ROOMS_HTTP_RATE_WINDOW` | — | `30.0` | `GET /rooms` rate-limit window (seconds) |
| `--meta-min-interval` | `PLAY_ALONG_META_MIN_INTERVAL` | — | `2.0` | Min seconds between host `meta` updates |
| `--meta-max-bytes` | `PLAY_ALONG_META_MAX_BYTES` | — | `512` | Max bytes for host `meta` payload |

## Run locally

When running from the monorepo, `PLAY_ALONG_TOKEN` is loaded automatically from `runtime/data/secrets.env` if not already set in the environment:

```powershell
# Windows (using the Hub venv or a dedicated relay venv)
hub\.venv\Scripts\python.exe relay\playalong_relay.py --host 127.0.0.1 --port 8765
```

```bash
# Linux / macOS
python3 -m venv relay/.venv
relay/.venv/bin/pip install -r relay/requirements.txt
PLAY_ALONG_TOKEN='choose-a-long-secret' \
  relay/.venv/bin/python relay/playalong_relay.py --host 127.0.0.1 --port 8765
```

Health check and room browser:

```bash
curl -fsS http://127.0.0.1:8765/health
curl -fsS http://127.0.0.1:8765/rooms
```

Restarting the relay drops live rooms. Hosts that keep dialing can reclaim named or private rooms within `reclaim_grace` (default `120`s).

In the desktop game (Settings → Connectivity):

- **Relay URL**: `ws://127.0.0.1:8765` for local testing (or your public `wss://...` endpoint)
- **Host secret (public room)**: the same secret as `PLAY_ALONG_TOKEN` for the reserved room (`official`), or any secret you choose for a custom public name
- **Public room name**: empty + secret → configured reserved room; custom slug + secret → that custom name; both empty → private 4-character room code

## Test

```powershell
hub\.venv\Scripts\python.exe -m pytest relay/test_playalong_relay.py -v
```

Or with a standalone venv:

```bash
python3 -m pip install -r relay/requirements.txt
python3 -m pytest relay/test_playalong_relay.py -v
```

## Server install (systemd)

`relay/playalong-relay.service` uses `/opt/spd-playalong-relay` and `/etc/spd-playalong-relay.env` as neutral deployment paths:

```bash
sudo useradd --system --home /opt/spd-playalong-relay --shell /usr/sbin/nologin playalong
sudo mkdir -p /opt/spd-playalong-relay
sudo cp relay/playalong_relay.py relay/requirements.txt /opt/spd-playalong-relay/
sudo python3 -m venv /opt/spd-playalong-relay/venv
sudo /opt/spd-playalong-relay/venv/bin/pip install -r /opt/spd-playalong-relay/requirements.txt
sudo cp relay/playalong-relay.service /etc/systemd/system/playalong-relay.service
echo 'PLAY_ALONG_TOKEN=choose-a-long-secret' | sudo tee /etc/spd-playalong-relay.env
sudo chmod 600 /etc/spd-playalong-relay.env
sudo systemctl daemon-reload
sudo systemctl enable --now playalong-relay
```

Put the same token in your host game settings (or `PLAY_ALONG_TOKEN` in `runtime/data/secrets.env`). Never commit secrets.

## Cloudflare Tunnel

TLS terminates at Cloudflare. The tunnel target is plain HTTP on localhost, which `cloudflared` uses for WebSocket as well:

```yaml
ingress:
  - hostname: playalong.example.com
    service: http://127.0.0.1:8765
  - service: http_status:404
```

In the Cloudflare dashboard, proxy the DNS record (orange cloud) so clients use `wss://playalong.example.com` on port 443, and ensure WebSockets are enabled on the zone.
