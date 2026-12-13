# SPD Stream Ecosystem 2.0 — Wire Contract Specification

**Protocol Version:** `v = 2`  
**Status:** Authoritative contract for parallel implementation across `hub/`, `companion/`, `stack/streamerbot/`, `stack/streamdeck/`, and `hub/tests/`.

> [!IMPORTANT]
> All live components speak exclusively to the **Stream Hub** (`127.0.0.1:5000` by default) over WebSocket or silent localhost HTTP.  
> **Forbidden in 2.0:** UDP broadcasts (`:5100`), temp file bridges (`spawn_result.txt`, `spend_disabled.txt`, `*_body.json`), direct Godot → Twitch/YouTube/Casterlabs API calls, and direct Godot → Game/OBS WebSockets.

---

## 0. Common Conventions

### 0.1 Hub WebSocket Envelope (`/ws/companion` and `/ws/streamerbot`)

Every message sent over `/ws/companion` or `/ws/streamerbot` MUST be a single UTF-8 JSON object with this envelope:

```json
{
  "v": 2,
  "type": "event_name",
  "ts": 1765630000,
  "payload": {}
}
```

| Field | Type | Required | Description |
|---|---|---|---|
| `v` | `int` | Yes | Protocol version. Always `2`. |
| `type` | `string` | Yes | `snake_case` message discriminator. |
| `ts` | `int` | Hub outbound: Yes; Inbound: Optional | Unix epoch seconds (UTC). Hub fills server time if omitted inbound. |
| `payload` | `object` | Yes | Typed JSON object for `type`. Never `null` (use `{}`). |

**Error Frame (Hub → any WS client):**
```json
{
  "v": 2,
  "type": "error",
  "ts": 1765630000,
  "payload": {
    "code": "invalid_payload",
    "message": "Missing required field 'profile_name'",
    "ref_type": "profile_select"
  }
}
```

**Keepalive (Bidirectional):**
- Client → Hub: `{"v": 2, "type": "ping", "ts": 1765630000, "payload": {"client_ts": 1765630000}}`
- Hub → Client: `{"v": 2, "type": "pong", "ts": 1765630000, "payload": {"client_ts": 1765630000}}`

### 0.2 Canonical Identifiers

- **`platform`**: `"twitch" | "youtube" | "tiktok" | "manual"`
- **Viewer key**: `(platform, username_lower)` in Hub SQLite; display `username` preserves original casing.
- **Currency**: Always integer **`amount_cents`** (USD cents). Never floating-point dollars on the wire.
- **Timestamps**: Integer Unix epoch seconds (`*_ts` / `ts`).
- **Request correlation**: `request_id` is a Hub-generated UUIDv4 string (or short unique hex string) attached to every Game WS command and echoed on `command_pending` and `command_result`.

---

## 1. Hub ↔ Godot Companion (`ws://127.0.0.1:5000/ws/companion`)

Godot maintains **one** persistent WebSocket (`hub_client.gd`) with automatic exponential/fixed reconnect (default `2.0s`). Both Main (1920×1080) and Vertical (1080×1920) canvases consume the single client's signals.

### 1.1 Hub → Godot Messages

#### `state_sync`
Sent **immediately** on WebSocket connect (and on full resync). Hydrates the entire Companion in one atomic frame.

```json
{
  "v": 2,
  "type": "state_sync",
  "ts": 1765630000,
  "payload": {
    "active_profile": "default",
    "profiles": ["default", "mainWaudio"],
    "settings_revision": 42,
    "settings": {
      "ui": {},
      "ui_vertical": {},
      "audio": {
        "output_device": "Default",
        "volume": 1.0,
        "mute": false,
        "shatter_sfx_enabled": true
      }
    },
    "connections": {
      "game_connected": true,
      "obs_connected": true,
      "streamerbot_connected": true,
      "casterlabs_connected": false
    },
    "obs_scene": "LIVE - MAIN",
    "game_snapshot": {},
    "bestiary": {},
    "earnings": {},
    "viewer_counts": {
      "twitch": 12,
      "youtube": 45,
      "tiktok": 88,
      "stale": {"twitch": false, "youtube": false, "tiktok": false},
      "errors": {}
    },
    "promos": {
      "active": [
        {"key": "cost_per_monster.rat", "end_ts": 1765630300}
      ],
      "default_free_minutes": 5,
      "double_points": {
        "active": false,
        "end_ts": 0,
        "seconds_remaining": 0
      }
    },
    "spend_enabled": true,
    "counters": {
      "total_fard": 120,
      "nine_challenge_deaths": 1314,
      "streamer_chat_score": {"streamer": 0, "chat": 0}
    },
    "hero_name": {
      "current": "",
      "poll_active": false
    }
  }
}
```

#### `connection_status`
Pushed whenever any upstream Hub bridge connects or disconnects.
```json
{
  "v": 2,
  "type": "connection_status",
  "ts": 1765630001,
  "payload": {
    "game_connected": true,
    "obs_connected": true,
    "streamerbot_connected": true,
    "casterlabs_connected": true
  }
}
```

#### `game_snapshot`
Relayed from Game WS (`:5001`) ~1 Hz or on game state change. `payload` is the verbatim `GameStateSnapshot` JSON object (including `identification.potions`, `identification.scrolls`, `hero`, `depth`, `seed`, `challenges`, `pacts`, `talents`, etc.).
```json
{
  "v": 2,
  "type": "game_snapshot",
  "ts": 1765630001,
  "payload": {
    "depth": 4,
    "seed": "ABC-DEF-GHI",
    "identification": {
      "potions": [],
      "scrolls": []
    }
  }
}
```

#### `command_pending`
Sent when the Hub accepts a viewer command and dispatches it to the Game WS.
```json
{
  "v": 2,
  "type": "command_pending",
  "ts": 1765630002,
  "payload": {
    "request_id": "req-7c9e6679",
    "command": "spawn",
    "args": ["rat"],
    "monster": "rat",
    "username": "viewer42",
    "platform": "twitch",
    "cost_charged": 5,
    "is_free": false,
    "text": "Spawning rat..."
  }
}
```

#### `command_result`
Sent when the Game WS confirms or rejects `request_id`. Replaces both direct Game WS observation and `spawn_result.txt`.
```json
{
  "v": 2,
  "type": "command_result",
  "ts": 1765630002,
  "payload": {
    "request_id": "req-7c9e6679",
    "result_type": "spawn_result",
    "command": "spawn",
    "success": true,
    "error": null,
    "username": "viewer42",
    "platform": "twitch",
    "points_remaining": 145,
    "is_free": false,
    "monster": "rat",
    "scroll_name": null,
    "gas_name": null,
    "item_name": null,
    "original_item_name": null,
    "buff_name": null,
    "debuff_name": null,
    "trap_name": null,
    "plant_name": null,
    "bomb_name": null,
    "ally_name": null,
    "ward_name": null,
    "mob_name": null,
    "effect_name": null,
    "rarity": null,
    "detail": null,
    "temporary": false,
    "duration_turns": 0
  }
}
```
*Note:* Optional detail fields that do not apply to the command may be omitted or `null`.

#### `play_sfx`
Directs Godot `CompanionAudio` to play a bundled sound from `companion/assets/sounds/`.
```json
{
  "v": 2,
  "type": "play_sfx",
  "ts": 1765630003,
  "payload": {
    "sound_id": "fard",
    "volume_scale": 1.0,
    "force": false
  }
}
```
Canonical `sound_id` values:
- `"fard"` — `!fard` sound (`fart-with-reverb.mp3`)
- `"summon"` — `!summon` sound
- `"shatter"` — Bestiary Shatter Event (`ShatterEvent1.mp3`)
- `"teleport"` — Teleport / special alert (`teleport.mp3`)
- `"paid_notice"` — Super Chat / sub / gift / cheer chime
- `"welcome"` — First words / follow / subscriber chime
- `"level_up"` — Bestiary level-up fanfare

#### `paid_notice`
Triggers `PaidNoticeOverlay` (YouTube Super Chat, Twitch sub/resub/bits, YouTube membership/gifts, TikTok gifts).
```json
{
  "v": 2,
  "type": "paid_notice",
  "ts": 1765630004,
  "payload": {
    "kind": "superchat",
    "platform": "youtube",
    "username": "Alice",
    "amount_cents": 500,
    "amount_display": "$5.00",
    "count": 1,
    "tier": "",
    "months": 0,
    "gift_name": "",
    "message": "Spawn a crab!",
    "donor_points_awarded": 5000,
    "ttl_sec": 6.0
  }
}
```
Allowed `kind` values: `"superchat" | "sub" | "resub" | "membership" | "gifted_subs" | "gifted_membership" | "cheer" | "tiktok_gift"`.

#### `welcome_toast`
Triggers `FirstWordsOverlay` / welcome queue.
```json
{
  "v": 2,
  "type": "welcome_toast",
  "ts": 1765630005,
  "payload": {
    "kind": "first_words",
    "platform": "twitch",
    "username": "viewer42",
    "ttl_sec": 7.0
  }
}
```
Allowed `kind` values: `"first_words" | "follow" | "subscriber" | "youtube_subscriber" | "tiktok_follow"`.

#### `tip_toast`
On-demand freeform reminder toast in the alert zone (yields to command alerts).
```json
{
  "v": 2,
  "type": "tip_toast",
  "ts": 1765630006,
  "payload": {
    "title": "Remember to !fard",
    "subtitle": "2x points while active",
    "ttl_sec": 5.0
  }
}
```

#### `bestiary_update`
Replaces `BestiaryPollService` HTTP polling. Matches `BestiaryHud` fields.
```json
{
  "v": 2,
  "type": "bestiary_update",
  "ts": 1765630007,
  "payload": {
    "level": 1,
    "zone": "Sewers",
    "bar_xp": 450,
    "bar_threshold": 1200,
    "last_level_up_ts": 0,
    "event_kind": null,
    "sprint": {
      "has_leader": true,
      "username": "viewer42",
      "xp": 180,
      "top": [
        {"rank": 1, "username": "viewer42", "xp": 180}
      ]
    },
    "heat": {
      "has_leader": true,
      "username": "Alice",
      "xp": 90
    },
    "hall_of_fame": [
      {"level": 1, "zone": "Sewers", "user": "Bob", "xp": 540}
    ],
    "shatter": {
      "enabled": true,
      "pip_fractions": [0.2, 0.4, 0.6, 0.8, 1.0],
      "claimed": [1, 2],
      "last_shatter_seq": 2,
      "active_until_ts": 1765630067
    }
  }
}
```
`event_kind` is `null`, `"level_up"`, or `"shatter"` so Godot triggers level-up banners without sequence-diffing hacks.

#### `summon_march`
Replaces `SummonPollService` HTTP polling. Triggers one monster march unit across Main and Vertical canvases.
```json
{
  "v": 2,
  "type": "summon_march",
  "ts": 1765630008,
  "payload": {
    "id": "sum-1765630008-1",
    "ts": 1765630008,
    "monster": "crab",
    "username": "viewer42",
    "platform": "tiktok",
    "badge": "gold",
    "heat_leader": false,
    "sprint_rank": 1,
    "crowned": true
  }
}
```
Allowed `badge` values: `"" | "heat" | "gold" | "silver" | "bronze"`.

#### `earnings_update`
Replaces `EarningsService` HTTP polling and local `earnings_ledger.json` replay queue.
```json
{
  "v": 2,
  "type": "earnings_update",
  "ts": 1765630009,
  "payload": {
    "month": "2026-12",
    "month_label": "December 2026",
    "goal_cents": 20000,
    "total_cents": 15250,
    "youtube_cents": 10000,
    "twitch_cents": 4250,
    "tiktok_cents": 1000,
    "manual_cents": 0,
    "donors": [
      {
        "username": "Alice",
        "total_cents": 7500,
        "youtube_cents": 7500,
        "twitch_cents": 0,
        "tiktok_cents": 0,
        "manual_cents": 0,
        "platform": "youtube",
        "events": 2
      }
    ]
  }
}
```

#### `viewer_counts`
Replaces `ViewerCountsService` (all Twitch/YouTube/Casterlabs polling moves to Hub).
```json
{
  "v": 2,
  "type": "viewer_counts",
  "ts": 1765630010,
  "payload": {
    "twitch": 12,
    "youtube": 45,
    "tiktok": 88,
    "stale": {
      "twitch": false,
      "youtube": false,
      "tiktok": false
    },
    "errors": {}
  }
}
```
*Note:* A count of `-1` or `null` indicates no reading yet; non-negative integer is live count.

#### `obs_scene_changed`
Relayed by Hub `obs_ws.py` from OBS `CurrentProgramSceneChanged` (and initial `GetCurrentProgramScene`).
```json
{
  "v": 2,
  "type": "obs_scene_changed",
  "ts": 1765630011,
  "payload": {
    "scene_name": "LIVE - PAUSE",
    "obs_connected": true
  }
}
```

#### `settings_sync`
Broadcast to all connected Companion clients (and `/points-config` UI) whenever settings or the active profile change.
```json
{
  "v": 2,
  "type": "settings_sync",
  "ts": 1765630012,
  "payload": {
    "profile_name": "default",
    "profiles": ["default", "mainWaudio"],
    "revision": 43,
    "source": "admin_ui",
    "settings": {}
  }
}
```
`source` is `"hub" | "admin_ui" | "companion" | "streamdeck"`.

#### `promo_state`
Replaces `FreePromosPanel` and `DoublePointsPanel` HTTP pollers.
```json
{
  "v": 2,
  "type": "promo_state",
  "ts": 1765630013,
  "payload": {
    "active": [
      {"key": "cost_per_monster.rat", "end_ts": 1765630313}
    ],
    "default_free_minutes": 5,
    "double_points": {
      "active": true,
      "end_ts": 1765630613,
      "seconds_remaining": 600
    }
  }
}
```

#### `spend_state`
Replaces `spend_disabled.txt` file-polling in `spend_indicator.gd`.
```json
{
  "v": 2,
  "type": "spend_state",
  "ts": 1765630014,
  "payload": {
    "enabled": true
  }
}
```

#### `counters_update`
Replaces `NineChallengeDeaths` HTTP polling and `totalfard.txt` / `streamer_chat_score.json`.
```json
{
  "v": 2,
  "type": "counters_update",
  "ts": 1765630015,
  "payload": {
    "total_fard": 121,
    "nine_challenge_deaths": 1315,
    "streamer_chat_score": {"streamer": 2, "chat": 5}
  }
}
```

### 1.2 Godot → Hub Messages

#### `settings_update`
Sent when the user tweaks and applies settings in Godot **F2**. Hub persists to SQLite `companion_profiles`, bumps `revision`, and broadcasts `settings_sync` with `source = "companion"`.
```json
{
  "v": 2,
  "type": "settings_update",
  "ts": 1765630020,
  "payload": {
    "profile_name": "default",
    "base_revision": 42,
    "settings": {
      "ui": {"alert_hold_sec": 3.5}
    }
  }
}
```

#### `profile_select` / `profile_save` / `profile_delete`
```json
{"v": 2, "type": "profile_select", "ts": 1765630021, "payload": {"profile_name": "mainWaudio"}}
{"v": 2, "type": "profile_save",   "ts": 1765630022, "payload": {"profile_name": "vertical_compact", "settings": {}}}
{"v": 2, "type": "profile_delete", "ts": 1765630023, "payload": {"profile_name": "old_profile"}}
```

#### `earnings_action`
Manual edits triggered from Godot **F2 → Earnings**. Hub updates SQLite and broadcasts `earnings_update`.
```json
{
  "v": 2,
  "type": "earnings_action",
  "ts": 1765630024,
  "payload": {
    "action": "set_goal",
    "goal_cents": 25000
  }
}
```
```json
{
  "v": 2,
  "type": "earnings_action",
  "ts": 1765630025,
  "payload": {
    "action": "add_manual",
    "username": "OfflineDonor",
    "platform": "manual",
    "amount_cents": 1000,
    "note": "Ko-fi tip"
  }
}
```
```json
{
  "v": 2,
  "type": "earnings_action",
  "ts": 1765630026,
  "payload": {
    "action": "reset_month"
  }
}
```

---

## 2. Hub ↔ Streamer.bot (`ws://127.0.0.1:5000/ws/streamerbot`)

Streamer.bot acts as a **thin two-way WebSocket pipe** (2 actions: inbound event forwarder + outbound command executor). All economy logic, `!kesha`/`!seed`/`!mimic`/`!challenge` info commands, cooldowns, and formatting live in the Hub.

### 2.1 Streamer.bot → Hub Messages

#### `hello`
Sent on WebSocket open.
```json
{
  "v": 2,
  "type": "hello",
  "ts": 1765630000,
  "payload": {
    "client": "streamerbot",
    "version": "0.2.x",
    "capabilities": ["chat_reply", "tts_speak"]
  }
}
```

#### `chat_message`
Forwarded for every Twitch and YouTube chat message (or command message + passive activity).
```json
{
  "v": 2,
  "type": "chat_message",
  "ts": 1765630030,
  "payload": {
    "platform": "twitch",
    "username": "viewer42",
    "display_name": "Viewer42",
    "user_id": "123456",
    "message": "!spawn rat",
    "is_first_words": false,
    "is_mod": false,
    "is_broadcaster": false,
    "is_subscriber": true,
    "message_id": "msg-uuid-1"
  }
}
```

#### `donation_event`
Forwarded once per paid Twitch/YouTube event. Hub updates `earnings_events`, awards `donor_points`, pushes `paid_notice` + `earnings_update` to Godot, and emits `tts_speak` back to Streamer.bot.
```json
{
  "v": 2,
  "type": "donation_event",
  "ts": 1765630031,
  "payload": {
    "platform": "youtube",
    "kind": "superchat",
    "username": "Alice",
    "amount_cents": 500,
    "count": 1,
    "tier": "",
    "months": 0,
    "bits": 0,
    "message": "Good luck on floor 5!",
    "event_id": "yt-sc-9981"
  }
}
```
Allowed `kind` values: `"superchat" | "sub" | "resub" | "membership" | "gifted_subs" | "gifted_membership" | "cheer"`.
- For Twitch cheers: set `bits` (e.g. `500`) and `amount_cents` (`500`, 1 bit = 1 cent).
- For Twitch/YouTube gifted subs/memberships: set `count` (number of gifts) and `tier` (`"1" | "2" | "3"`).
- `event_id` is used by Hub for idempotency (ignoring exact duplicate retries within 60s).

#### `community_event`
Forwarded for follows, free YouTube subscribers, and Twitch Channel Point redemptions.
```json
{
  "v": 2,
  "type": "community_event",
  "ts": 1765630032,
  "payload": {
    "platform": "twitch",
    "kind": "channel_points",
    "username": "viewer42",
    "reward_title": "Convert to Donor Points",
    "reward_id": "rw-123",
    "input": "",
    "event_id": "cp-8812"
  }
}
```
Allowed `kind` values: `"follow" | "youtube_subscriber" | "channel_points"`.

#### `passive_earn_batch`
Periodic viewer list / active chatter batch for passive point earning.
```json
{
  "v": 2,
  "type": "passive_earn_batch",
  "ts": 1765630033,
  "payload": {
    "platform": "twitch",
    "usernames": ["viewer42", "Alice", "Bob"]
  }
}
```

#### `stream_lifecycle`
Triggered on Stream Online / Stream Offline in Streamer.bot.
```json
{
  "v": 2,
  "type": "stream_lifecycle",
  "ts": 1765630034,
  "payload": {
    "state": "online",
    "platform": "all"
  }
}
```
Allowed `state`: `"online" | "offline"`. Allowed `platform`: `"twitch" | "youtube" | "all"`.

### 2.2 Hub → Streamer.bot Messages

#### `chat_reply`
Streamer.bot sends `text` to Twitch chat, YouTube chat, or both.
```json
{
  "v": 2,
  "type": "chat_reply",
  "ts": 1765630035,
  "payload": {
    "platform": "twitch",
    "text": "@viewer42 spawned a Rat! (145 pts left)",
    "reply_to_id": "msg-uuid-1"
  }
}
```
Allowed `platform`: `"twitch" | "youtube" | "both"`. `reply_to_id` is optional/nullable.

#### `tts_speak`
Streamer.bot forwards `text` to its native **Speaker.bot → Speak** sub-action. Works for *any* Hub event (Twitch/YouTube donations, TikTok gifts, promos, Bestiary milestones).
```json
{
  "v": 2,
  "type": "tts_speak",
  "ts": 1765630036,
  "payload": {
    "text": "Alice sent a $5.00 Super Chat: Good luck on floor 5!",
    "voice_alias": null,
    "priority": "normal"
  }
}
```
`voice_alias`: optional Speaker.bot voice alias (`null` = default voice). `priority`: `"normal" | "high"`.

---

## 3. Hub ← Casterlabs Caffeinated KOI WebSocket (`:8092`)

Hub's `casterlabs_ws.py` connects outbound to Casterlabs Caffeinated's local realtime widget socket. Credentials live **only** in `runtime/data/secrets.env` (`CASTERLABS_WIDGET_URL` or `CASTERLABS_PLUGIN_ID` / `CASTERLABS_WIDGET_ID` / `CASTERLABS_AUTH` / `CASTERLABS_PORT=8092`).

### 3.1 Connection URL

```text
ws://127.0.0.1:{port}/api/plugin/{pluginId}/widget/{widgetId}/realtime?authorization={authorization}
```
If `CASTERLABS_WIDGET_URL` is provided (standard Caffeinated browser source URL containing `?pluginId=...&widgetId=...&authorization=...&port=8092`), Hub parses those query parameters and builds the WebSocket URL automatically.

### 3.2 Handshake & Keepalive (Casterlabs Wire Format)

- On inbound `{"type": "INIT", ...}` → Hub MUST reply `{"type": "READY", "data": {}}`
- On inbound `{"type": "PING", ...}` → Hub MUST reply `{"type": "PONG", "data": {}}`

### 3.3 Inbound Packets Consumed by Hub

#### `KOI_STATICS` (Viewer Counts & Live Status)
```json
{
  "type": "KOI_STATICS",
  "data": {
    "viewerCounts": {
      "TIKTOK": 88
    },
    "streamStates": {
      "TIKTOK": {
        "is_live": true
      }
    }
  }
}
```
- Hub extracts the TikTok viewer count (supporting nested `viewerCounts.TIKTOK` int or dict with `viewer_count`/`viewers`/`count`/`value`) and checks `streamStates.TIKTOK.is_live`.
- If `is_live == false`, TikTok viewer count resets to `0`. Hub publishes updated `viewer_counts` to `/ws/companion`.

#### `KOI` (TikTok Live Events Only)
Casterlabs wraps KOI events as `{"type": "KOI", "data": { ... }}` (or `event_type` directly inside `data`).

> [!IMPORTANT]
> **Deduplication Rule:** `casterlabs_ws.py` MUST filter KOI `CHAT`, `DONATION`, and `FOLLOW` events strictly to `platform == "TIKTOK"` (checking `streamer.platform` or `sender.platform`, case-insensitive). Twitch and YouTube events arrive exclusively via `/ws/streamerbot`.

| KOI `event_type` | Key Fields in `data` | Hub Internal Normalization |
|---|---|---|
| `CHAT` | `sender.displayname` (fallback `sender.username`), `message` (or joined `fragments[].text`), `id`, `sender.roles` | Routed into `economy.py` as `chat_message(platform="tiktok", ...)`. **Read-only:** Hub suppresses `chat_reply` for `platform == "tiktok"` (visual/SFX confirmation plays on Godot Vertical/Main overlay). |
| `DONATION` | `sender.displayname`, `donations[]` (`name`, `amount`, `currency`, `count`), `message`, `id` | Converted to `amount_cents` (`coins * tiktok_cents_per_coin` or USD amount if already fiat), routed as `donation_event(platform="tiktok", kind="tiktok_gift", ...)`: writes `earnings_events`, grants `donor_points`, pushes `paid_notice` + `earnings_update` to Godot, and sends `tts_speak` to Streamer.bot → Speaker.bot. |
| `FOLLOW` | `follower.displayname` (fallback `sender.displayname`), `id` | Routed as `community_event(platform="tiktok", kind="tiktok_follow", ...)` → pushes `welcome_toast` to Godot. |

---

## 4. Hub ↔ Game Mod WebSocket (`ws://127.0.0.1:5001`)

The Java desktop mod (`StreamingServer.java`) runs a flat-JSON WebSocket server on `127.0.0.1:5001` (configurable in SPD Settings). Hub's `game_ws.py` is the **sole client** connecting to `:5001` in 2.0.

### 4.1 Hub → Game Commands (Flat JSON)

Every command sent by Hub MUST include `"command"` and `"request_id"` (UUID string). When triggered by a viewer, include `"username"`.

| `command` | Required / Optional Fields | Expected Result `type` | Result Detail Fields (on `success: true`) |
|---|---|---|---|
| `ping` | `request_id` | `ping_result` | `version` |
| `spawn` | `request_id`, `monster` (lowercase slug), `username` | `spawn_result` | `monster` |
| `champion` | `request_id`, `monster`, `username` | `champion_result` | `monster` |
| `gold` | `request_id`, `amount` (1–100, default 5), `username` | `gold_result` | *(none)* |
| `gas` | `request_id`, `username` | `gas_result` | `gas_name` |
| `curse` | `request_id`, `slot` (optional; `""` = random), `class_kit_curse_duration_turns` (default 100), `username` | `curse_result` | `item_name`, `temporary`, `duration_turns` |
| `scroll` | `request_id`, `username` | `scroll_result` | `scroll_name` |
| `wand` | `request_id`, `tier` (optional `-1` or `0`–`3`), `username` | `wand_result` | `effect_name`, `rarity` |
| `buff` | `request_id`, `username` | `buff_result` | `buff_name` |
| `debuff` | `request_id`, `username` | `debuff_result` | `debuff_name` |
| `trap` | `request_id`, `username` | `trap_result` | `trap_name` |
| `plant` | `request_id`, `username` | `plant_result` | `plant_name` |
| `bomb` | `request_id`, `username` | `bomb_result` | `bomb_name` |
| `transmute` | `request_id`, `username` | `transmute_result` | `item_name`, `original_item_name` |
| `summon_bee` | `request_id`, `username` | `summon_bee_result` | `ally_name` |
| `ward` | `request_id`, `username` | `ward_result` | `ward_name` |
| `heal` | `request_id`, `username` | `heal_result` | `buff_name` |
| `cleanse` | `request_id`, `username` | `cleanse_result` | `buff_name` |
| `dew` | `request_id`, `username` | `dew_result` | `item_name` |
| `corrupt_ally` | `request_id`, `username` | `corrupt_ally_result` | `mob_name` |
| `hex` | `request_id`, `username` | `hex_result` | `debuff_name` |
| `degrade` | `request_id`, `username` | `degrade_result` | `debuff_name` |
| `sabotage` | `request_id`, `username` | `sabotage_result` | `buff_name` |
| `ring_of_wealth` | `request_id`, `username` | `ring_of_wealth_result` | `detail` |
| `set_hero_name` | `request_id`, `name` | `set_hero_name_result` | `name` |
| `spawn_scale_config` | `request_id`, plus `spawn_scale` keys (`overall_power`, etc.) | `spawn_scale_config_result` | *(none)* |
| `play_along_catchup_config` | `request_id`, `play_along_catchup` (object) | `catchup_result` | `message` |
| `catchup_describe` | `request_id` | `catchup_result` | `message` |
| `catchup_catalog` | `request_id` | `catchup_catalog_result` | `names` (`string[]`) |
| `catchup_validate` | `request_id`, `items` (string), `allow_artifacts` (bool) | `catchup_validate_result` | `unknown` (`string[]`), `capped` (`string[]`) |
| `streamer_search_items` | `request_id`, `query`, `limit` (default 12) | `streamer_debug_result` | `detail` |
| `streamer_give_item` | `request_id`, `item`, `quantity` (default 1), `level` (default 0) | `streamer_debug_result` | `detail` |
| `streamer_apply_buff` | `request_id`, `buff`, `duration` | `streamer_debug_result` | `detail` |
| `streamer_apply_debuff` | `request_id`, `debuff`, `duration` | `streamer_debug_result` | `detail` |
| `streamer_set_hero_level` | `request_id`, `level` | `streamer_debug_result` | `detail` |
| `streamer_goto_floor` | `request_id`, `depth` | `streamer_debug_result` | `detail` |
| `streamer_*` | `request_id` (e.g. `streamer_heal_all`, `streamer_give_bags`, `streamer_identify_all`, `streamer_reveal_map`, `streamer_goto_stairs_down`, `streamer_goto_stairs_up`) | `streamer_debug_result` | `detail` |

### 4.2 Game → Hub Messages (Flat JSON)

1. **Full `GameStateSnapshot`** — JSON object with **no top-level `type` field**. Sent immediately on connect and ~1 Hz during gameplay. Hub caches it and relays it inside `game_snapshot` to `/ws/companion`.
2. **`ui_state`** — `{"type": "ui_state", "source": "shattered-pixel-dungeon", "scene": "GameScene", "open_windows": ["WndBag"]}` → drives Hub `obs_ws.py` dynamic UI rules.
3. **`ui_layout`** — `{"type": "ui_layout", "source": "shattered-pixel-dungeon", "item_info": {...}}` → drives Hub `obs_ws.py` inventory crop updates.
4. **Gameplay events** — `{"type": "hero_died", "source": "shattered-pixel-dungeon", ...}` / `{"type": "boss_slain", ...}` → Hub updates `nine_challenge_deaths` (when 9-challenge run active), Play Along rewards, hero-name Goo poll triggers, and broadcasts `counters_update`.
5. **Command results (`*_result`)** — `{"type": "<cmd>_result", "request_id": "...", "success": true|false, "error": "...", "username": "...", ...}` → Hub resolves pending `request_id` Future (timeout default `5.0s`), commits/refunds SQLite points, broadcasts `command_result` to `/ws/companion`, and sends `chat_reply` to `/ws/streamerbot` (when not TikTok).

---

## 5. Stream Deck → Hub Silent HTTP (`http://127.0.0.1:5000/api/streamdeck/*`)

All Stream Deck actions use silent HTTP (`POST` with `Content-Type: application/json`, empty body `{}` allowed where no params are required). Zero PowerShell console flashes, zero local temp files.

### 5.1 Standard Response Shape

Success (`HTTP 200`):
```json
{
  "ok": true,
  "data": {}
}
```
Error (`HTTP 400` / `404` / `503`):
```json
{
  "ok": false,
  "error": "Human-readable reason"
}
```

### 5.2 Endpoints

| Method & Path | Request JSON Body | Side Effects |
|---|---|---|
| `GET /api/streamdeck/state` | *(none)* | Returns `{spend_enabled, active_profile, default_free_minutes, active_promos, double_points, connections}` for button feedback. |
| `POST /api/streamdeck/promo/free` | `{"cost_key": "cost_per_monster.rat", "minutes": null, "announce": false}` | Activates a timed free promo (`minutes: null` uses SQLite `default_free_minutes`). Broadcasts `promo_state` to Godot; if `announce: true`, emits `chat_reply` + optional `tts_speak` to Streamer.bot. |
| `POST /api/streamdeck/promo/duration` | `{"minutes": 5}` | Updates `default_free_minutes` (clamped `1..1440`) in SQLite and broadcasts `promo_state`. |
| `POST /api/streamdeck/promo/cancel-all` | `{}` | Clears all active free promos in SQLite and broadcasts `promo_state`. |
| `POST /api/streamdeck/spend/toggle` | `{}` | Flips `spend_enabled` in SQLite and broadcasts `spend_state` to Godot. |
| `POST /api/streamdeck/spend/on` | `{}` | Sets `spend_enabled = true` and broadcasts `spend_state`. |
| `POST /api/streamdeck/spend/off` | `{}` | Sets `spend_enabled = false` and broadcasts `spend_state`. |
| `POST /api/streamdeck/profile/{name}` | `{}` | Switches active Companion profile in SQLite and broadcasts `settings_sync` (`source: "streamdeck"`). |
| `POST /api/streamdeck/double-points` | `{"action": "start" \| "extend" \| "stop", "minutes": 5}` | Starts, extends, or stops global 2× points timer and broadcasts `promo_state`. |
| `POST /api/streamdeck/sfx` | `{"sound_id": "fard", "volume_scale": 1.0}` | Broadcasts `play_sfx` to `/ws/companion`. |
| `POST /api/streamdeck/debug/give` | `{"item": "PlateArmor", "quantity": 1, "level": 3}` | Dispatches `streamer_give_item` over Game WS and returns result. |
| `POST /api/streamdeck/debug/{action}` | `{}` or action-specific (`{"level": 10}`, `{"depth": 6}`, `{"buff": "Haste", "duration": 50}`) | Dispatches corresponding `streamer_*` Game WS command (`heal-all`, `give-bags`, `identify-all`, `reveal-map`, `goto-stairs-down`, `goto-stairs-up`, `set-level`, `goto-floor`, `buff`, `debuff`). |

---

## 6. Offline Event Simulator (`POST /api/debug/simulate`)

Used by automated tests and the `/points-config` **Simulator** tab to dry-run the entire 2.0 stack without live Twitch, YouTube, TikTok, or Game connections.

```json
{
  "source": "streamerbot",
  "event_type": "chat_message",
  "payload": {
    "platform": "twitch",
    "username": "TestViewer",
    "message": "!spawn rat"
  },
  "mock_game_result": {
    "success": true,
    "monster": "rat"
  }
}
```

| Field | Required | Allowed Values / Notes |
|---|---|---|
| `source` | Yes | `"streamerbot" | "casterlabs" | "game" | "obs" | "streamdeck"` |
| `event_type` | Yes | Any canonical event type for `source` (e.g. `chat_message`, `donation_event`, `community_event`, `koi_chat`, `koi_gift`, `koi_follow`, `koi_statics`, `hero_died`, `boss_slain`, `obs_scene_changed`) |
| `payload` | Yes | Matches the exact schema defined in Sections 1–5 for that source & event type |
| `mock_game_result` | No | When set and Game WS is disconnected, Hub resolves the dispatched command locally with this mock result so full end-to-end Godot + Streamer.bot flows can be verified offline |

Response (`HTTP 200`):
```json
{
  "ok": true,
  "dispatched": {
    "companion_messages": [],
    "streamerbot_messages": [],
    "game_commands": []
  }
}
```
