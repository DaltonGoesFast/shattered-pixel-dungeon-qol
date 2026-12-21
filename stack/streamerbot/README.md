# Streamer.bot 2.0 — Thin WebSocket Pipe (`stack/streamerbot/`)

In **SPD Stream Ecosystem 2.0**, Streamer.bot is reduced from ~33 v1 actions, `curl.exe` calls, temp `*_body.json` files, and UDP broadcasts down to **2 thin actions** talking to the Stream Hub over a single persistent WebSocket (`ws://127.0.0.1:5000/ws/streamerbot`), adhering strictly to [docs/WIRE_CONTRACT.md](../../docs/WIRE_CONTRACT.md) §2.

- **ZERO economy logic** (all points, cooldowns, promos, `!kesha`, `!seed`, `!mimic`, `!challenge`, `!spawn`, `!fard`, `!summon`, donations, and formatting live in `hub/`).
- **ZERO `curl.exe` / PowerShell / temp body files / UDP `:5100`**.
- **Native Speaker.bot → Speak** for all Hub-driven TTS (`tts_speak`), including Twitch, YouTube, TikTok gifts, promos, and milestones.

---

## Files

| File | Purpose |
|---|---|
| [spd-stream-2.0.sb](spd-stream-2.0.sb) | Native Streamer.bot `SBAE` import string (paste into **Import**) |
| [spd-stream-2.0-export.json](spd-stream-2.0-export.json) | Human-readable diffable JSON equivalent of `spd-stream-2.0.sb` |
| [HubInboundForwarder.cs](HubInboundForwarder.cs) | Source C# for Action 1 (`SPD2 - Hub Inbound Forwarder`) |
| [HubOutboundExecutor.cs](HubOutboundExecutor.cs) | Source C# for Action 2 (`SPD2 - Hub Outbound Executor`) |

---

## 1. Portable Setup & Import

1. Extract **Streamer.bot** (`1.0.x`) into gitignored `runtime/streamerbot/` (`runtime/streamerbot/Streamer.bot.exe`).
2. Connect your **Twitch** and **YouTube** broadcaster/bot accounts in **Platforms**.
3. Connect **Speaker.bot** in **Integrations → Speaker.bot** (`127.0.0.1:7580`, Auto-Connect + Auto-Reconnect).
4. Click **Import** in Streamer.bot, paste the contents of [spd-stream-2.0.sb](spd-stream-2.0.sb), and import both actions + queues + the `SPD Stream Hub` WebSocket Client.
5. Verify **Servers/Clients → WebSocket Clients** has **1 entry** at index `0`:
   - **Name:** `SPD Stream Hub`
   - **Endpoint:** `ws://127.0.0.1:5000/ws/streamerbot`
   - **Auto Connect:** Enabled
   - **Auto Reconnect:** Enabled (`2` sec)
6. Open each action's **Execute C# Code** sub-action and click **Compile** once to confirm zero errors (no external DLL references required).

---

## 2. Action & Trigger Bindings

### Action 1: `SPD2 - Hub Inbound Forwarder` (`HubInboundForwarder.cs`)

Forwards every Twitch & YouTube platform event to Hub as a `v: 2` JSON envelope (`hello`, `chat_message`, `donation_event`, `community_event`, `passive_earn_batch`, `stream_lifecycle`, `poll_status`, `poll_update`, `poll_result`).

| Trigger Category | Streamer.bot Trigger | EventType ID | Hub `type` / `kind` |
|---|---|---|---|
| Core → WebSocket → Custom Client | **Open / Connected** (`SPD Stream Hub`) | `803` | `hello` |
| Twitch → Chat | **Chat Message** | `133` | `chat_message` (`is_first_words: false`) |
| YouTube → Chat | **Message** | `4003` | `chat_message` (`is_first_words: false`) |
| Twitch → Chat | **First Words** | `120` | `chat_message` (`is_first_words: true`) |
| YouTube → Chat | **First Words** | `4016` | `chat_message` (`is_first_words: true`) |
| YouTube → Super Chat | **Super Chat** | `4006` | `donation_event` (`kind: "superchat"`) |
| YouTube → Super Sticker | **Super Sticker** | `4007` | `donation_event` (`kind: "supersticker"`) |
| YouTube → Jewels | **Jewels Gifted** | `4030` | `donation_event` (`kind: "youtube_jewels"`) |
| Twitch → Cheers | **Cheer** | `102` | `donation_event` (`kind: "cheer"`, `amount_cents = bits`) |
| Twitch → Subscriptions | **Subscription** | `103` | `donation_event` (`kind: "sub"`) |
| Twitch → Subscriptions | **Resubscription** | `104` | `donation_event` (`kind: "resub"`) |
| Twitch → Subscriptions | **Gift Subscription** | `105` | `donation_event` (`kind: "gifted_subs"`, skips `fromSubBomb=true`) |
| Twitch → Subscriptions | **Gift Bomb** | `106` | `donation_event` (`kind: "gifted_subs"`, `count = totalGifts`) |
| YouTube → Memberships | **New Sponsor** | `4008` | `donation_event` (`kind: "membership"`) |
| YouTube → Memberships | **Member Milestone** | `4009` | `donation_event` (`kind: "membership"`) |
| YouTube → Memberships | **Membership Gift** | `4014` | `donation_event` (`kind: "gifted_membership"`) |
| Twitch → Channel | **Follow** | `101` | `community_event` (`kind: "follow"`) |
| YouTube → Channel | **New Subscriber** | `4018` | `community_event` (`kind: "youtube_subscriber"`) |
| Twitch → Channel Points | **Reward Redemption** *(All Rewards)* | `112` | `community_event` (`kind: "channel_points"`) |
| Twitch → General | **Present Viewers** | `124` | `passive_earn_batch` (`platform: "twitch"`) |
| YouTube → General | **Present Viewers** | `4017` | `passive_earn_batch` (`platform: "youtube"`) |
| Twitch → Channel | **Stream Online** | `154` | `stream_lifecycle` (`state: "online"`, `platform: "twitch"`) |
| Twitch → Channel | **Stream Offline** | `155` | `stream_lifecycle` (`state: "offline"`, `platform: "twitch"`) |
| YouTube → Broadcast | **Broadcast Started** | `4001` | `stream_lifecycle` (`state: "online"`, `platform: "youtube"`) |
| YouTube → Broadcast | **Broadcast Ended** | `4002` | `stream_lifecycle` (`state: "offline"`, `platform: "youtube"`) |
| Twitch → Polls | **Poll Created** | `125` | `poll_status` (`status: "created"`, `platform: "twitch"`) |
| Twitch → Polls | **Poll Updated** | `126` | `poll_update` (`platform: "twitch"`, live choice tallies) |
| Twitch → Polls | **Poll Completed** | `127` | `poll_result` (`status: "completed"`, `platform: "twitch"`) |
| Twitch → Polls | **Poll Terminated** | `161` | `poll_result` (`status: "terminated"`, `platform: "twitch"`) |
| YouTube → Polls | **Poll Started** | `4028` | `poll_status` (`status: "created"`, `platform: "youtube"`) |
| YouTube → Polls | **Poll Updated** | `4029` | `poll_update` (`platform: "youtube"`, live option tallies) |
| YouTube → Polls | **Poll Closed** | `4027` | `poll_result` (`status: "completed"`, `platform: "youtube"`) |

> **Note on Channel Points (`112`):** In the import, `rewardId` is `null` (matches any Channel Point reward). Hub inspects `reward_title` / `reward_id` to decide which rewards grant points. You may optionally filter to specific reward IDs in Streamer.bot after import.
>
> **Note on TikTok:** Do **not** wire TikTok into Streamer.bot. TikTok chat, gifts, follows, and viewer counts enter Hub exclusively via `casterlabs_ws.py` (KOI WS `:8092`).

---

### Action 2: `SPD2 - Hub Outbound Executor` (`HubOutboundExecutor.cs`)

| Trigger Category | Streamer.bot Trigger | EventType ID | Handled Hub `type` |
|---|---|---|---|
| Core → WebSocket → Custom Client | **Message** (`SPD Stream Hub`) | `805` | `chat_reply` → `CPH.SendMessage` / `CPH.TwitchReplyToMessage` / `CPH.SendYouTubeMessage`<br>`tts_speak` → `CPH.TtsSpeak` (**Speaker.bot → Speak**)<br>`poll_create` → `CPH.TwitchPollCreate` + conditional **YouTube → Polls → Create Poll** (`4011`) when a monitored YouTube broadcast is active (reports `poll_status` per platform back to Hub)<br>`poll_end` → `CPH.TwitchPollTerminate` + conditional **YouTube → Polls → End Poll** (`4012`)<br>`ping` → replies `pong` |

Sub-action chain in Action 2 (all bundled in `spd-stream-2.0.sb`):
1. `HubOutboundExecutor.cs` (`type: 99999`) — handles every outbound Hub frame; sets `hubYtPollAction` to `"create"` or `"end"` (and `hubPollTitle`, `hubPollOpt1..4`) only when a YouTube poll action is needed and a monitored broadcast is active.
2. **If/Else** (`%hubYtPollAction% == "create"`) → **YouTube → Polls → Create Poll** (`type: 4011`, `broadcast: 0`, `question: "%hubPollTitle%"`, `options: ["%hubPollOpt1%", "%hubPollOpt2%", "%hubPollOpt3%", "%hubPollOpt4%"]`).
3. **If/Else** (`%hubYtPollAction% == "end"`) → **YouTube → Polls → End Poll** (`type: 4012`, `broadcast: 0`).

---

## 3. Troubleshooting

- **WebSocket client index:** If you have other WebSocket Clients configured ahead of `SPD Stream Hub`, either move `SPD Stream Hub` to index `0` or add a **Set Argument** sub-action before the C# step setting `hubWsClientIndex` to its zero-based index.
- **Hub restart recovery:** Because Auto-Reconnect is enabled on `SPD Stream Hub`, when `scripts/launch-stream.ps1` restarts the Hub after a crash, Streamer.bot reconnects within ~2 seconds and automatically fires `WebsocketClientOpen` (`803`) → `hello`.
