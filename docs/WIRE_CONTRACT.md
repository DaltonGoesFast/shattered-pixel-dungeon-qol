# SPD Stream Ecosystem 2.0 — Wire Contract Specification

**Protocol Version:** `v = 2`  
**Status:** Authoritative contract for parallel implementation across `hub/`, `companion/`, `stack/streamerbot/`, `stack/streamdeck/`, and `hub/tests/`.

> [!IMPORTANT]
> All live components speak exclusively to the **Stream Hub** (`127.0.0.1:5000` by default) over WebSocket or silent localhost HTTP.  
> **Forbidden in 2.0:** UDP broadcasts (`:5100`), temp file bridges (`spawn_result.txt`, `spend_disabled.txt`, `*_body.json`), direct Godot → Twitch/YouTube/TikTok API calls, and direct Godot → Game/OBS WebSockets.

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
      "tiktok_connected": false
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
    "tiktok_connected": true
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
Triggers `PaidNoticeOverlay` (YouTube Super Chat/Super Sticker/Jewels, Twitch sub/resub/bits, YouTube membership/gifts, TikTok gifts).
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
Allowed `kind` values: `"superchat" | "supersticker" | "sub" | "resub" | "membership" | "gifted_subs" | "gifted_membership" | "cheer" | "tiktok_gift" | "youtube_jewels"`.
- `"supersticker"` renders using the Super Chat notice style in Companion.
- `"youtube_jewels"` displays `gift_name` (fallback `"YouTube Gift"`), optional `count`, and USD value from `amount_cents` (`2 Jewels = 1 Ruby = $0.01 USD`, i.e., `amount_cents = round(jewels * 0.5)`).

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
Replaces `ViewerCountsService` (all Twitch/YouTube/TikTok polling moves to Hub).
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
  "ts": 1765630025,
  "payload": {
    "action": "set_progress",
    "total_cents": 15000,
    "note": "Ad revenue / manual adjustment"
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
    "version": "1.0.x",
    "capabilities": ["chat_reply", "tts_speak", "poll_create", "poll_end"]
  }
}
```

#### `chat_message`
Forwarded for every Twitch and YouTube chat message (or command message + passive activity). Optional visual metadata fields (`user_color`, `emotes`, `badges`) are forwarded when exposed by Streamer.bot and consumed by the Hub Chat Overlay (§9).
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
    "message_id": "msg-uuid-1",
    "user_color": "#9146ff",
    "emotes": [
      {"name": "Kappa", "url": "https://static-cdn.jtvnw.net/...", "start": 0, "end": 4}
    ],
    "badges": [
      {"name": "subscriber", "url": "https://static-cdn.jtvnw.net/..."}
    ]
  }
}
```
*Note:* `user_color` defaults to `""`, and `emotes` / `badges` default to `[]` if absent or unavailable.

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
    "gift_name": "",
    "message": "Good luck on floor 5!",
    "event_id": "yt-sc-9981"
  }
}
```
Allowed `kind` values: `"superchat" | "supersticker" | "sub" | "resub" | "membership" | "gifted_subs" | "gifted_membership" | "cheer" | "youtube_jewels"`.
- For Twitch cheers: set `bits` (e.g. `500`) and `amount_cents` (`500`, 1 bit = 1 cent).
- For Twitch/YouTube gifted subs/memberships: set `count` (number of gifts) and `tier` (`"1" | "2" | "3"`).
- For YouTube Jewels gifts (`"youtube_jewels"`): set `gift_name`, `count` (combo count, min `1`), and `amount_cents = round(jewels * 0.5)` (2 Jewels = 1 Ruby = `$0.01 USD`).
- For YouTube Super Stickers (`"supersticker"`): set `amount_cents` and optional `message` (same fields as `"superchat"`).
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

#### `poll_status`
Sent by Streamer.bot immediately after handling `poll_create` / `poll_end` (or when `TwitchPollCreated` / `YouTubePollStarted` fires) so Hub knows which native platforms successfully started a poll versus which are offline/unavailable.
```json
{
  "v": 2,
  "type": "poll_status",
  "ts": 1765630037,
  "payload": {
    "poll_id": "poll-a1b2c3d4",
    "platform": "twitch",
    "status": "created",
    "platform_poll_id": "tw-poll-9988",
    "title": "Name the hero",
    "error": ""
  }
}
```
Allowed `platform`: `"twitch" | "youtube"`. Allowed `status`: `"created" | "failed" | "unavailable" | "ended"`. `poll_id` may be `null` / `""` for trigger-sourced events (Hub matches active poll by `title`).

#### `poll_update`
Forwarded on `TwitchPollUpdated` (`126`) / `YouTubePollUpdated` (`4029`) with latest per-platform vote tallies (replaces that platform's tally idempotently without double-counting).
```json
{
  "v": 2,
  "type": "poll_update",
  "ts": 1765630055,
  "payload": {
    "poll_id": null,
    "platform": "youtube",
    "platform_poll_id": "",
    "title": "Name the hero",
    "status": "active",
    "total_votes": 14,
    "choices": [
      {"text": "Sir Bonk", "votes": 6},
      {"text": "Gooey", "votes": 5},
      {"text": "PixelBob", "votes": 2},
      {"text": "RatKing", "votes": 1}
    ]
  }
}
```

#### `poll_result`
Forwarded on `TwitchPollCompleted` (`127`), `TwitchPollTerminated` (`161`), `TwitchPollArchived` (`473`), or `YouTubePollClosed` (`4027`). Hub combines final vote tallies across active platforms, finalizes once all active platforms complete (or on fallback timeout), dispatches `set_hero_name` over Game WS, announces the winner via `chat_reply` (`platform: "both"`), and emits a Companion `tip_toast`.
```json
{
  "v": 2,
  "type": "poll_result",
  "ts": 1765630098,
  "payload": {
    "poll_id": null,
    "platform": "twitch",
    "platform_poll_id": "tw-poll-9988",
    "title": "Name the hero",
    "status": "completed",
    "total_votes": 22,
    "choices": [
      {"text": "Sir Bonk", "votes": 10},
      {"text": "Gooey", "votes": 7},
      {"text": "PixelBob", "votes": 3},
      {"text": "RatKing", "votes": 2}
    ]
  }
}
```
Allowed `status`: `"completed" | "terminated" | "archived"`. Unrelated streamer polls whose `title` / `choices` do not match Hub's active poll are ignored cleanly.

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

#### `poll_create`
Directs Streamer.bot to start native platform polls on Twitch (`CPH.TwitchPollCreate`) and/or YouTube (conditional **YouTube → Polls → Create Poll** sub-action when a monitored broadcast is active). Streamer.bot replies with per-platform `poll_status` frames.
```json
{
  "v": 2,
  "type": "poll_create",
  "ts": 1765630037,
  "payload": {
    "poll_id": "poll-a1b2c3d4",
    "title": "Name the hero",
    "options": ["Sir Bonk", "Gooey", "PixelBob", "RatKing"],
    "duration_sec": 60,
    "platforms": ["twitch", "youtube"],
    "channel_points_per_vote": 0
  }
}
```

#### `poll_end`
Directs Streamer.bot to close active native platform poll(s) (used automatically at `duration_sec` for YouTube polls which lack server-side auto-close timers, and on early manual finalization).
```json
{
  "v": 2,
  "type": "poll_end",
  "ts": 1765630097,
  "payload": {
    "poll_id": "poll-a1b2c3d4",
    "platforms": ["youtube"],
    "twitch_poll_id": ""
  }
}
```
`twitch_poll_id` is optional (included when terminating an active Twitch poll early).

---

## 3. Hub ← Native `TikTokLiveBridge` (`hub/app/bridges/tiktok_live.py`)

Hub's `TikTokLiveBridge` connects directly to TikTok Live using the `TikTokLive` Python library (`>=6.0.0`). Credentials live **only** in `runtime/data/secrets.env`:

- `TIKTOK_USERNAME` — TikTok handle to monitor (leading `@` stripped automatically).
- `EULERSTREAM_API_KEY` — Optional EulerStream signing API key assigned to `WebDefaults.tiktok_sign_api_key` before constructing `TikTokLiveClient`.

Runtime settings in `runtime/data/config.json`:

- `tiktok_cents_per_coin` (default `0.5`) — USD cents per TikTok gift coin/diamond.
- `tiktok_poll_interval_sec` (default `30.0`) — Live-status polling interval while offline with auto-connect enabled.

### 3.1 Lifecycle & Manual Controls

- While offline and `auto_connect` is `true`, Hub polls TikTok live status every `tiktok_poll_interval_sec` (`status: "waiting"`). When the room goes live, Hub connects automatically (`status: "connected"`) and pauses polling until disconnect/`LiveEndEvent`.
- Exposed status payload (`get_status()`):
  `{"connected": bool, "status": "connected" | "waiting" | "connecting" | "disconnected" | "unconfigured", "username": str, "auto_connect": bool, "has_euler_key": bool, "last_error": str}`.
- Controlled from `/points-config` via `POST /api/admin/tiktok/connect`, `POST /api/admin/tiktok/disconnect`, and `POST /api/admin/tiktok/auto-connect` (§7.2).

### 3.2 Inbound Events Normalized by Hub

> [!IMPORTANT]
> **Single-Platform Rule:** `TikTokLiveBridge` ingests **TikTok-only** events (`platform="tiktok"`). Twitch and YouTube events arrive exclusively via `/ws/streamerbot`.

| `TikTokLive` Event | Hub Internal Normalization |
|---|---|
| `CommentEvent` | Normalized to `chat_message(platform="tiktok", username, display_name, user_id, message, is_first_words, is_mod, is_broadcaster, is_subscriber, message_id, user_color, emotes, badges)`. Routes into `economy.py` (**read-only**: `chat_reply` to Streamer.bot is suppressed for TikTok) and `chat_overlay.py` (`/ws/chat`). |
| `GiftEvent` | Deduplicates streakable gifts (`gift.streakable && event.streaking` ignored until final streak event). Computes `amount_cents = round(diamond_count * repeat_count * tiktok_cents_per_coin)` and routes as `donation_event(platform="tiktok", kind="tiktok_gift", amount_cents, count, gift_name, message, event_id)` → `earnings.py`, `paid_notice`, `tts_speak`, and `chat_overlay.py`. |
| `FollowEvent` | Routed as `community_event(platform="tiktok", kind="tiktok_follow", username)` → Companion `welcome_toast` and `chat_overlay.py`. |
| `RoomUserSeqEvent` | Calls `on_tiktok_viewers(count, True)` → updates `viewer_counts.tiktok`. |
| `LiveEndEvent` | Calls `on_tiktok_viewers(0, False)` → resets TikTok viewer count to `0` and returns bridge to polling when auto-connect is enabled. |

Every inbound event also emits an inspector trace via `on_inspector_event({"direction": "in", "channel": "tiktok", "frame": ...})`.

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
2. **`ui_state`** — `{"type": "ui_state", "source": "shattered-pixel-dungeon", "scene": "<scene_id>", "open_windows": ["journal" | "inventory" | "item_info"]}` → drives Hub `obs_ws.py` dynamic UI If/Then rules.
   - Canonical `ui_state.scene` IDs: `"game" | "alchemy" | "journal" | "interlevel" | "title" | "start" | "hero_select" | "rankings" | "play_along_lobby" | "welcome"` (plus fallback scene names such as `"surface"`, `"amulet"`, `"news"`, `"changes"`, `"about"`, `"supporter"`, `"unknown"`).
   - `"play_along_lobby"` is emitted whenever `PlayAlongLobbyScene` is active and matched by Hub `obs_ws.py` alongside menu scenes (`"title"`, `"rankings"`), with `normalize_ui_scene()` also accepting legacy `"playalonglobby"` / `"PlayAlongLobbyScene"` aliases.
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
| `GET /api/streamdeck/state` | *(none)* | Returns `{spend_enabled, active_profile, default_free_minutes, active_promos, double_points, hero_name, connections}` for button feedback. |
| `POST /api/streamdeck/promo/free` | `{"cost_key": "cost_per_monster.rat", "minutes": null, "announce": false}` | Activates a timed free promo (`minutes: null` uses SQLite `default_free_minutes`). Broadcasts `promo_state` to Godot; if `announce: true`, emits `chat_reply` + optional `tts_speak` to Streamer.bot. |
| `POST /api/streamdeck/promo/duration` | `{"minutes": 5}` | Updates `default_free_minutes` (clamped `1..1440`) in SQLite and broadcasts `promo_state`. |
| `POST /api/streamdeck/promo/cancel-all` | `{}` | Clears all active free promos in SQLite and broadcasts `promo_state`. |
| `POST /api/streamdeck/spend/toggle` | `{}` | Flips `spend_enabled` in SQLite and broadcasts `spend_state` to Godot. |
| `POST /api/streamdeck/spend/on` | `{}` | Sets `spend_enabled = true` and broadcasts `spend_state`. |
| `POST /api/streamdeck/spend/off` | `{}` | Sets `spend_enabled = false` and broadcasts `spend_state`. |
| `POST /api/streamdeck/profile/{name}` | `{}` | Switches active Companion profile in SQLite and broadcasts `settings_sync` (`source: "streamdeck"`). |
| `POST /api/streamdeck/companion/toggle` | `{"target": "starting_soon" \| "nine_challenge_deaths", "action": "toggle" \| "on" \| "off"}` | Toggles (or explicitly sets) a Companion UI visibility flag (`ui.starting_soon_visible` / `ui.nine_challenge_deaths_panel_visible`) in the active SQLite profile and broadcasts `settings_sync` (`source: "streamdeck"`). `action` defaults to `"toggle"`. |
| `POST /api/streamdeck/double-points` | `{"action": "start" \| "extend" \| "stop", "minutes": 5}` | Starts, extends, or stops global 2× points timer and broadcasts `promo_state`. |
| `POST /api/streamdeck/sfx` | `{"sound_id": "fard", "volume_scale": 1.0}` | Broadcasts `play_sfx` to `/ws/companion`. |
| `POST /api/streamdeck/hero-name/poll/start` | `{}` or optional `{"count": 4, "duration_sec": 60, "title": "Name the hero", "platforms": ["twitch", "youtube"], "channel_points_per_vote": 0, "force": false}` | Picks eligible names from HeroNameService pot and dispatches native Twitch + YouTube `poll_create` over `/ws/streamerbot`. |
| `POST /api/streamdeck/hero-name/poll/finalize` | `{}` | Ends any still-open native platform poll (`poll_end`), tallies combined votes, dispatches `set_hero_name` to Game WS, and announces winner. |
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
| `source` | Yes | `"streamerbot" | "tiktok" | "game" | "obs" | "streamdeck"` |
| `event_type` | Yes | Any canonical event type for `source` (e.g. `chat_message`, `donation_event`, `community_event`, `chat`, `gift`, `donation`, `follow`, `viewers`, `live_end`, `hero_died`, `boss_slain`, `obs_scene_changed`) |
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

---

## 7. Admin Control Panel REST API (`http://127.0.0.1:5000/api/admin/*`)

Powers the `/points-config` web dashboard and live administration workflows. All persistent state lives in Hub SQLite (9 tables; viewer undo snapshots are stored in `counters_state["viewer_undo_snapshot"]` and spend refund state is stored in `audit_log.payload_json`).

### 7.1 Hydrated State (`GET /api/admin/state`)

Returns the full `state_sync` object (§1.1) plus `economy_config`, `obs_rules`, `companion_clients`, `tiktok` (`TikTokLiveBridge.get_status()`), `chat_overlay_urls`, and:
- `death_cost`: `{"enabled": bool, "deaths": int, "multiplier": float, "display": str}`
- `session`: `{"stream_started_at": int, "stream_offline_at": int|null, "pending_end": bool, "retry_after_sec": int|null, "debounce_hours": float, "fard_used": string[], "fard_used_count": int, "first_words": string[], "first_words_count": int}`
- `spawn_cost_preview`: `{"depth": int|null, "base": {mob: int}, "costs": {mob: int}, "champion": {mob: int}}`
- `bestiary_config`: full `bestiary_config` object
- `earnings_events`: list of individual `earnings_events` rows for the active month (newest first)
- `viewer_undo_meta`: `{"available": bool, "ts": int, "label": str, "count": int}`

### 7.2 Endpoints

| Method & Path | Request Query / JSON Body | Response & Side Effects |
|---|---|---|
| `GET /api/admin/state` | *(none)* | Full hydrated admin dashboard state (§7.1). |
| `GET /api/admin/economy` | *(none)* | Current `economy_config` object. |
| `PUT /api/admin/economy` | Partial `economy_config` keys + optional `default_free_minutes` | Updates SQLite `economy_config`, updates `promos.default_free_minutes` when passed, and pushes `spawn_scale_config` / `play_along_catchup_config` to Game WS if connected. |
| `POST /api/admin/economy/death-cost/reset` | *(none)* | Resets session death cost counter to `0`; returns `{"ok": true, "death_cost": {...}}`. |
| `GET /api/admin/viewers` | `?search=&platform=&limit=500&offset=0` (`limit` 1–1000) | Returns `{"viewers": [...], "count": int}`. |
| `POST /api/admin/viewers/adjust` | `{"username", "platform"?, "chat_points"?, "donor_points"?, "chat_delta"?, "donor_delta"?}` | Sets or adjusts viewer points; returns `{"ok": true, "viewer": {...}}`. |
| `POST /api/admin/viewers/chat-to-donor` | `{"percent": 0..100, "targets"?: [{"platform"?, "username"}]}` | Saves undo snapshot, moves `floor(chat * percent / 100)` from `chat_points` to `donor_points`; returns `{"ok": true, "affected": int, "converted_total": int, "viewer_undo_meta": {...}}`. |
| `POST /api/admin/viewers/undo` | *(none)* | Restores viewers from `counters_state["viewer_undo_snapshot"]` (`400` if none); returns `{"ok": true, "restored_count": int, "label": str, "viewer_undo_meta": {...}}`. |
| `POST /api/admin/viewers/clear-chat` | *(none)* | Saves undo snapshot, zeroes `chat_points` for all viewers; returns `{"ok": true, "affected": int, "viewer_undo_meta": {...}}`. |
| `POST /api/admin/viewers/clear-donor` | *(none)* | Saves undo snapshot, zeroes `donor_points` for all viewers; returns `{"ok": true, "affected": int, "viewer_undo_meta": {...}}`. |
| `POST /api/admin/viewers/prune` | `{"inactive_days": int, "donor_below": int, "max_chat_only"?: int\|null}` | Saves undo snapshot, deletes viewers matching inactivity (`last_activity_ts < now - inactive_days*86400` when `inactive_days > 0`), `donor_points < donor_below`, and optional `chat_points <= max_chat_only`; returns `{"ok": true, "removed": int, "viewer_undo_meta": {...}}`. |
| `GET /api/admin/viewers/export-csv` | *(none)* | Returns `text/csv` attachment with columns `platform,username,chat_points,donor_points,last_activity_ts,total_summons,sprint_xp`. |
| `POST /api/admin/viewers/import-csv` | `{"csv_text": str, "mode": "merge"\|"replace"}` | Saves undo snapshot, imports CSV rows; returns `{"ok": true, "imported": int, "mode": str, "viewer_undo_meta": {...}}`. |
| `POST /api/admin/viewers/cpr-convert` | `{"username": str, "platform"?: str, "channel_points": int, "donor_points"?: int}` | Credits `donor_points` (defaults to `channel_points // 20` if `donor_points <= 0`); returns `{"ok": true, "donor_added": int, "viewer": {...}}`. |
| `DELETE /api/admin/viewers/{platform}/{username}` | *(none)* | Deletes viewer row; returns `{"ok": bool}`. |
| `GET /api/admin/activity` | `?kind=all\|spend\|summon\|failed&search=&limit=100` | Returns `{"events": [{id, ts, kind, category, event_type, platform, username, command, monster, cost, chat_used, donor_used, refunded, summary}]}`. |
| `POST /api/admin/activity/{audit_id}/refund` | *(none)* | Refunds `chat_used` / `donor_used` (fallback `cost`) to viewer and marks `refunded: true` in `audit_log.payload_json` (`400` if already refunded, `404` if missing); returns `{"ok": true, "audit_id": int, "refunded_chat": int, "refunded_donor": int, "viewer": {...}}`. |
| `GET /api/admin/session` | *(none)* | Returns `{"ok": true, "session": {...}}`. |
| `POST /api/admin/session/start` | *(none)* | Starts/resets stream session (`handle_stream_lifecycle(online)`); returns `{"ok": true, "session": {...}}`. |
| `POST /api/admin/session/schedule-end` | *(none)* | Schedules debounced stream end (`handle_stream_lifecycle(offline)`); returns `{"ok": true, "session": {...}}`. |
| `POST /api/admin/session/force-end` | *(none)* | Saves viewer undo snapshot and executes `execute_session_end_autobank()`; returns `{"ok": true, "result": {...}, "session": {...}, "viewer_undo_meta": {...}}`. |
| `POST /api/admin/session/clear-flag` | `{"flag": "fard_used"\|"first_words", "username": str}` | Clears per-user session flag; returns `{"ok": true, "removed": bool, "session": {...}}`. |
| `GET /api/admin/earnings` | `?month=YYYY-MM` (optional) | Returns `{"earnings": {...}, "config": {...}, "events": [...]}` (individual ledger rows newest first). |
| `PUT /api/admin/earnings/config` | `{"goal_cents"?, "auto_rollover"?, "active_month"?, "pricing"?, "tiktok_cents_per_coin"?}` | Updates `earnings_config` and broadcasts `earnings_update`; returns `{"ok": true, "earnings": {...}}`. |
| `PUT /api/admin/earnings/progress` | `{"total_cents": int, "month"?: str, "note"?: str}` | Sets the month's total goal progress by maintaining a single anonymous `manual_adjustment` row (`400` if below sum of recorded donations) and broadcasts `earnings_update`; returns `{"ok": true, "earnings": {...}, "events": [...]}`. |
| `POST /api/admin/earnings/manual` | `{"username"?, "platform"?, "amount_cents": int, "note"?}` | Inserts a manual earning entry and broadcasts `earnings_update`; returns `{"ok": true, "earnings": {...}}`. |
| `DELETE /api/admin/earnings/events/{event_row_id}` | *(none)* | Deletes a single `earnings_events` row by ID (`404` if missing) and broadcasts `earnings_update`; returns `{"ok": true, "deleted": {...}, "earnings": {...}, "events": [...]}`. |
| `POST /api/admin/earnings/reset` | `{}` or `{"month"?: str}` | Deletes all `earnings_events` rows for the target month and broadcasts `earnings_update`; returns `{"ok": true, "earnings": {...}}`. |
| `PUT /api/admin/bestiary/config` | Partial or full `bestiary_config` object | Persists to `economy_config["bestiary_config"]` and broadcasts `bestiary_update`; returns `{"ok": true, "config": {...}, "bestiary": {...}}`. |
| `GET /api/admin/play-along/linked` | *(none)* | Returns `{"ok": true, "clients": [...]}` from live snapshot `play_along_clients` or `counters_state["play_along_linked"]` (defaults to `[]`). |
| `POST /api/admin/play-along/catchup/validate` | `{"all_regions_bonus_items": str, "regions": {"goo", "tengu", "dm300", "king"}}` | Validates `name[+N][xM]` token syntax (`+0..+5`, `x1..x20`, no empty/malformed tokens); returns `{"ok": bool, "errors": string[], "parsed_count": int}`. |
| `POST /api/admin/debug/action` | `{"action": str}` | Allowlisted `streamer_*` Game WS action (`username: "Streamer"`): `streamer_heal_all`, `streamer_identify_all`, `streamer_reveal_map`, `streamer_goto_stairs_down`, `streamer_goto_stairs_up`, `streamer_give_bags`, `streamer_catchup_test`, `streamer_catchup_apply_goo`, `streamer_catchup_apply_tengu`, `streamer_catchup_apply_dm300`, `streamer_catchup_apply_king`. |
| `POST /api/admin/debug/search` | `{"query": str, "limit"?: int}` | Proxies `streamer_search_items` to Game WS (`username: "Streamer"`). |
| `POST /api/admin/debug/give-item` | `{"item": str, "quantity"?: int, "level"?: int}` | Proxies `streamer_give_item` to Game WS (`username: "Streamer"`). |
| `POST /api/admin/debug/set-level` | `{"level": int}` | Proxies `streamer_set_hero_level` to Game WS (`username: "Streamer"`). |
| `POST /api/admin/debug/goto-floor` | `{"depth": int}` | Proxies `streamer_goto_floor` to Game WS (`username: "Streamer"`). |
| `POST /api/admin/debug/apply-buff` | `{"buff": str, "duration"?: float, "is_debuff"?: bool}` | Proxies `streamer_apply_buff` (`{buff, duration}`) or `streamer_apply_debuff` (`{debuff, duration}`) to Game WS (`username: "Streamer"`). |
| `GET /api/admin/hero-name` | *(none)* | Returns full `hero_name_state` (`current`, `poll_active`, active `poll` with per-platform status/votes, `pot`, `winners`, `blocklist`, `last_result`). |
| `PUT /api/admin/hero-name/blocklist` | `{"blocklist": string[]}` | Replaces hero-name blocklist; returns `{"ok": true, "blocklist": [...]}`. |
| `POST /api/admin/hero-name/poll/start` | `{}` or optional `{"count"?: 4, "duration_sec"?: 60, "title"?: "Name the hero", "platforms"?: ["twitch", "youtube"], "channel_points_per_vote"?: 0, "force"?: false}` | Starts native Twitch + YouTube hero-name poll (`poll_create` over `/ws/streamerbot`) and arms YouTube close + fallback finalize timers. |
| `POST /api/admin/hero-name/poll/finalize` | *(none)* | Immediately finalizes active hero-name poll (`poll_end` for open platforms, `set_hero_name` over Game WS, `chat_reply` announcement, Companion `tip_toast`). |
| `POST /api/admin/hero-name/apply` | `{}` or `{"name"?: str}` | Dispatches `set_hero_name` over Game WS for `name` (validates & persists as `current`) or re-applies existing `current` hero name. |
| `GET /api/admin/polls` | *(none)* | Returns `custom_poll_state` (`poll_active`, active `poll` with per-platform status/votes, `last_result`). |
| `POST /api/admin/polls/start` | `{"title": str, "options": string[], "duration_sec"?: 60, "platforms"?: ["twitch", "youtube"], "channel_points_per_vote"?: 0, "announce_winner"?: true, "force"?: false}` | Starts a custom cross-platform Twitch + YouTube poll (`poll_create` over `/ws/streamerbot`) and arms YouTube close + fallback finalize timers. |
| `POST /api/admin/polls/end` | `{}` or `{"announce_winner"?: bool}` | Immediately ends active custom poll (`poll_end` for open platforms), computes combined winner, and optionally announces winner via `chat_reply`. |
| `GET /api/admin/chat-overlay` | *(none)* | Returns `{"ok": true, "config": {...}, "crowns": {...}, "yt_emotes": [...], "yt_badges": [...], "tiktok": {...}, "urls": {"main": "http://127.0.0.1:5000/chat-overlay?slot=main", "vertical": "http://127.0.0.1:5000/chat-overlay?slot=vertical"}}`. |
| `PUT /api/admin/chat-overlay` | `{"config": {...}}` or flat partial config object | Deep-merges into SQLite `economy_config["chat_overlay_config"]` (normalizing `command_whitelist` and `reply_whitelist`), broadcasts `config_sync` to `/ws/chat`, and returns `{"ok": true, "config": {...}}`. |
| `POST /api/admin/chat-overlay/reset` | `{}` | Resets `chat_overlay_config` to defaults, broadcasts `config_sync`, returns `{"ok": true, "config": {...}}`. |
| `POST /api/admin/chat-overlay/test` | `{"kind": "chat"\|"crown"\|"command"\|"bot_reply"\|"gift"\|"donation"\|"follow"\|"first_words"\|"yt_emote", "platform"?: str, "command_name"?: str}` | Injects a synthetic overlay message/event on `/ws/chat` for live styling preview. |
| `POST /api/admin/chat-overlay/clear` | `{}` | Clears the Hub chat overlay history ring buffer and broadcasts `clear_chat`. |
| `POST /api/admin/tiktok/connect` | `{}` | Triggers `TikTokLiveBridge.connect_now()`. |
| `POST /api/admin/tiktok/disconnect` | `{}` | Triggers `TikTokLiveBridge.disconnect_now()`. |
| `POST /api/admin/tiktok/auto-connect` | `{"enabled": bool}` | Enables or disables automatic TikTok Live polling/reconnect (`TikTokLiveBridge.set_auto_connect`). |

---

## 8. Play Along Installed-Client REST API (`http://127.0.0.1:5000/api/playalong/*`)

Called locally by the host's Java game (`PlayAlongServer.java`) to bridge installed Play Along clients to Stream Hub's SQLite economy, Bestiary, and `!link` account linking. Linked client tokens are persisted in SQLite `counters_state["play_along_linked_tokens"]`.

| Method & Path | Request Query / JSON Body | Response & Side Effects |
|---|---|---|
| `POST /api/playalong/link-request` | `{"token": str}` | Allocates (or refreshes) a 6-char uppercase `!link` code (300s TTL) for `token`. Returns `{"ok": true, "code": "ABCDEF", "expires_in": 300, "linked": {...}\|null}`. Redeemed via `!link <CODE>` in Twitch/YouTube chat. |
| `GET /api/playalong/client-state` | `?token=<clientToken>&depth=<int>` | Returns economy costs (`costs`, `monster_costs`, `champion_costs`), `spend_disabled`, `double_points_active`, `double_points_sec_left`, `death_cost_mult`, `bank_ratio_manual`, `free_keys`, `disabled_commands`, `bestiary` summary, and `user` (`linked`, `username`, `platform`, `chat_pts`, `donor_pts`, `total_pts`, `chat_cap`, `fard_used`, `summon_cooldown_sec`). |
| `POST /api/playalong/client-command` | `{"token": str, "rawMessage": str}` | Executes a `!command` on behalf of the linked viewer with `suppress_reply=true` (never posts to Twitch/YouTube chat). Returns `{"ok": bool, "message": str, "pts": int\|null, "state": {...}}`. |
| `POST /api/playalong/milestone-reward` | `{"sessionId": str, "token": str, "username": str, "milestone": "goo"\|"tengu"\|"dm300"\|"king"\|"yog"\|"victory"}` | Awards boss/victory points once per `(sessionId, username, milestone)` using `play_along_rewards` config. Returns `{"ok": true, "awarded": int, "username": str, "label": str, "kind": "chat"\|"donor", "pts": int}`. |
| `POST /api/playalong/kill-exp-reward` | `{"sessionId": str, "token": str, "username": str, "exp": int, "depth": int}` | Awards donor points (`floor(exp * kill_donor_per_exp)`) when `kill_rewards_enabled` is true. Returns `{"ok": true, "awarded": int, "username": str, "exp": int, "depth": int, "pts": int}`. |
| `GET /api/playalong/linked-clients` | *(none)* | Lists linked clients (`token_prefix`, `username`, `platform`, `linked_at`). |
| `DELETE /api/playalong/linked-clients/{target}` | *(none)* | Unlinks client(s) matching `target` (token or username). Returns `{"ok": true, "removed": int}`. |

---

## 9. Hub Chat Overlay (`GET /chat-overlay` & `WS /ws/chat`)

Replaces Casterlabs browser sources with a Hub-served, live-configurable multi-platform chat overlay.

### 9.1 OBS Browser Source URLs

- **Main overlay (`CHAT` source):** `http://127.0.0.1:5000/chat-overlay?slot=main`
- **Vertical overlay (`Browser` source):** `http://127.0.0.1:5000/chat-overlay?slot=vertical`

### 9.2 `chat_overlay_config` Schema (SQLite `economy_config["chat_overlay_config"]`)

Deep-merged with defaults on read and partial `PUT /api/admin/chat-overlay` updates:

- **`shared`**:
  - Typography & layout: `font_family` (default `"SPD Pixel"` backed by `/static/assets/fonts/pixel_font.ttf`), `custom_font_family`, `text_color`, `line_height`, `message_gap_px`, `message_bg_color`, `message_radius_px`, `animation` (`"slide"`), `custom_css`.
  - Readability outlines & shadows: `text_outline_mode` (default `"thin"`), `text_outline_color`, `drop_shadow_mode` (default `"pixel"`), `drop_shadow_color`.
  - Identity & platform styling: `show_platform_icons`, `platform_icon_color_mode` (`"brand"`), `username_color_mode` (`"user"`), `custom_username_color`, `platform_colors` (`twitch`, `youtube`, `tiktok`), `use_role_colors`, `broadcaster_color`, `mod_color`, `sub_color`, `show_role_badges`.
  - SPD & YouTube flair: `show_crowns` (Bestiary Sprint ranks 1–3 → `gold`/`silver`/`bronze` + Heat leader → `heat` PNGs from `/static/assets/crowns/`), `show_emotes`, `yt_emote_prefix` (custom YouTube emojis scanned from `/static/assets/yt_emotes/`). YouTube member armor badges are resolved from SQLite `counters_state["youtube_member_months"]` using `/static/assets/yt_badges/` (`member_0m_cloth.png`, `member_1m_leather.png`, `member_2m_chain.png`, `member_6m_scale.png`, `member_12m_plate.png`).
  - Block-by-default command/reply filtering: `commands_mode` (`"whitelist"`), `command_whitelist` (`string[]`, normalized lowercase with leading `!` stripped; empty = hide all commands), `bot_replies_mode` (`"whitelist"`), `reply_whitelist` (`string[]`, normalized; empty = hide all bot replies).
  - Event visibility: `show_donations`, `show_follows`, `show_first_words`.
- **`slots.main` / `slots.vertical`**: Per-slot overrides for `fade_sec` (`0` main, `20` vertical), `font_size_px` (`16` main, `18` vertical), `max_messages` (`30` main, `12` vertical), `align`, `direction` (`"bottom-up"`), `message_bg_opacity`, and `platforms` (`{"twitch": true, "youtube": true, "tiktok": true}`).

### 9.3 WebSocket `/ws/chat` Frames

Unlike `/ws/companion` and `/ws/streamerbot`, `/ws/chat` uses flat JSON frames with a top-level `type`:

| `type` | Payload Fields | Purpose |
|---|---|---|
| `init` | `config`, `crowns` (`{username_lower: ["gold"\|"silver"\|"bronze"\|"heat"]}`), `yt_emotes` (`[{name, url}]`), `history` (up to 40 items) | Sent immediately on connect so clients hydrate and apply live slot/whitelist filters even to history items. |
| `chat_message` | `item`: `{id, ts, platform, username, display_name, message, user_color, is_mod, is_broadcaster, is_subscriber, is_first_words, is_command, command_name, is_bot, reply_cmd, emotes, badges, member_badge_url, crowns}` | Broadcast for every Twitch, YouTube, and TikTok message plus Hub-tagged bot replies (raw bot echoes matching `bot_username` are suppressed). |
| `chat_event` | `item`: `{id, ts, kind, platform, username, title, subtitle, amount_display, message, crowns}` | Broadcast for donations, gifts, follows, and `first_words` notices. |
| `config_sync` | `config` | Live config update pushed immediately after `PUT /api/admin/chat-overlay` or `/reset`. |
| `crowns_update` | `crowns` | Live Bestiary Sprint/Heat crown holder map pushed on Bestiary updates. |
| `clear_chat` | *(none)* | Clears rendered messages after `POST /api/admin/chat-overlay/clear`. |
