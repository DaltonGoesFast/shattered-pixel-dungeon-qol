# SPD Stream Ecosystem 2.0 — Finalized Architecture & Refactor Spec

> [!IMPORTANT]
> This spec captures all 9 decisions locked during the `/grill-me` architecture review. It is ready to serve as the master blueprint for creating and building the clean 2.0 monorepo fork side-by-side without touching your live v1 setup.

---

## 1. Guiding Principles & Locked Decisions

| Area | Decision | Why It Improves Your Workflow |
|---|---|---|
| **North Star** | Daily workflow & clarity first, with clean tinkerer portability via setup docs/scripts | No compromises to your stream features, while keeping paths, secrets, and binaries cleanly separated |
| **Repo Structure** | **1 clean monorepo fork** (keeps `upstream` = `00-Evan/shattered-pixel-dungeon`) + unified 2.0 agent rules | Single `git clone`, atomic cross-stack commits, clean upstream SPD merges, and AI guardrails that prevent v1 sprawl from creeping back |
| **Core Topology** | **Strict Hub-and-Spoke (All-WebSocket live bus)** | Every live component has exactly **1 wire** to the Hub; zero UDP, zero file bridges, zero duplicate dedup hacks |
| **Resilience** | `launch-stream.ps1` watchdog restarts Hub on crash; Game, OBS, Godot, SB, Casterlabs auto-reconnect + instant `state_sync` | Closing/reopening Godot or Game mid-stream recovers immediately with zero lost state |
| **Audio & TTS** | **All SFX** (`!fard`, `!summon`, shatter, alerts) live in **Godot `CompanionAudio`**; **Streamer.bot** triggers **Speaker.bot TTS** driven by Hub payloads | One volume/device/mute control for all SFX, zero external sound paths, and Speaker.bot TTS unlocked for *any* event (donations, TikTok gifts, promos, milestones) |
| **Streamer.bot** | **Two-way WebSocket** (`ws://127.0.0.1:5000/ws/streamerbot`); `!kesha`/`!seed`/`!mimic`/`!challenge` folded into Hub | Deletes ~20 C# scripts, `curl.exe`, and all temp JSON body files; Hub can push unprompted chat/TTS announcements anytime |
| **Casterlabs & TikTok** | **All-in for 2.0:** Hub owns Twitch/YouTube/Casterlabs viewer counts AND ingests **TikTok chat commands & gifts** from Casterlabs KOI WS (`:8092`) | TikTok, Twitch, and YouTube share one economy, bestiary, earnings ledger, Godot alerts, and Speaker.bot TTS — with zero extra apps |
| **Secrets** | Single gitignored `runtime/data/secrets.env` (Twitch, YouTube, OBS WS, Casterlabs auth, Play Along token) | Zero secrets in Godot configs, OBS scene templates, or Streamer.bot exports |
| **Companion Settings** | **Hub SQLite = single source of truth**; both Godot **F2** and `/points-config` edit live over WS | Ends remote-sync race conditions forever; Stream Deck can even switch Companion profiles |
| **OBS & Stream Deck** | **5 plugins only** on portable OBS 32.2.2 (dropping unused `advanced-scene-switcher`); Stream Deck uses **silent HTTP** calls to `/api/streamdeck/*` | Zero PowerShell console flashes, zero hardcoded Stream Deck paths, portable scene collection with `{{ROOT}}` & `{{CASTERLABS_AUTH}}` |
| **Cutover** | **Side-by-side** in a new local folder (`spd-stream-2.0`); ship & prove Core Live Stack first (with Event Simulator + `migrate_v1.py`), then polish `tools/vod/` & Play Along defaults | Zero risk to your live stream while building and dry-running 2.0 |

---

## 2. Architecture: All-WebSocket Hub-and-Spoke

```mermaid
flowchart LR
    Game["Game Mod (Java)<br/>WS :5001"] <-->|WS v2| Hub
    OBS["OBS 32.2.2 Portable (5 plugins)<br/>WS :4455"] <-->|OBS WS| Hub
    SB["Streamer.bot (Thin Pipe)<br/>2-Action WS Client"] <-->|WS /ws/streamerbot| Hub
    SB -->|Native Speak| Speaker["Speaker.bot TTS"]
    Caster["Casterlabs (Caffeinated)<br/>KOI WS :8092"] -->|TikTok Chat, Gifts, Viewers| Hub
    Caster -.->|Browser Source| OBS
    APIs["Twitch / YouTube APIs"] -->|Viewer Counts| Hub
    SD["Stream Deck<br/>(Silent HTTP)"] -->|POST /api/streamdeck/*| Hub
    Admin["Browser Admin UI<br/>/points-config + Simulator"] <-->|HTTP + WS| Hub

    Hub["STREAM HUB (FastAPI + SQLite)<br/>runtime/data/hub.db + secrets.env"] <-->|Single WS /ws/companion| Godot["Godot Companion<br/>(Main + Vertical + CompanionAudio)"]
    Godot -.->|Window Capture + Audio| OBS
```

### Example End-to-End Flows (Comparing v1 vs. 2.0)

1. **Viewer types `!spawn rat` (Twitch, YouTube, or TikTok):**
   - **Twitch/YouTube:** Streamer.bot forwards JSON over `/ws/streamerbot` → Hub checks SQLite balance/promos/cooldowns → Hub sends `{command: "spawn", monster: "rat", request_id}` to Game WS and pushes `command_pending` to Godot → Game confirms `spawn_result(request_id)` → Hub commits SQLite, pushes `command_result` (visual + SFX) to Godot, and sends `{reply_twitch/reply_youtube}` back to Streamer.bot.
   - **TikTok:** Casterlabs KOI WS delivers chat event → Hub runs the **exact same router** → visual confirmation & SFX play on the vertical Godot overlay *(no TikTok chat reply needed since KOI is read-only)*.
2. **YouTube Super Chat or TikTok Gift:**
   - Arrives once (via Streamer.bot WS or Casterlabs KOI WS) → Hub writes `earnings` + `donor_points` to SQLite → pushes `paid_notice` + `earnings_update` to Godot WS → pushes `{action: "tts", text: "..."}` to Streamer.bot WS → **Speaker.bot speaks** (even for TikTok gifts!).
3. **Stream Deck button ("Free Rats — 5 min"):**
   - Stream Deck sends silent `POST /api/streamdeck/promo/free` → Hub updates SQLite, pushes `promo_state` to Godot WS immediately, and optionally pushes a chat announcement + Speaker.bot TTS to Streamer.bot WS.
4. **Mid-stream Godot or Hub restart:**
   - **Godot restarts:** Reconnects to `/ws/companion` → receives immediate `state_sync` (all settings, active profile, game snapshot, bestiary, earnings, viewer counts, promos, OBS scene).
   - **Hub crashes:** `launch-stream.ps1` watchdog restarts Hub in ~1s → Game/OBS/Godot/SB/Casterlabs auto-reconnect and resync cleanly while OBS/stream/game never drop.

---

## 3. Monorepo Layout (`spd-stream-2.0`)

```text
spd-stream-2.0/
├── AGENTS.md                                   # Unified 2.0 architecture rules & scope fences
├── .cursor/rules/                              # Updated 2.0 workflow & Hub-and-Spoke guardrails
├── core/ desktop/ android/ ios/ SPD-classes/   # Java Game Mod (Pacts/QoL/Play Along kept intact; WS v2 polish)
├── hub/                                        # Replaces "Lastest UI/" (FastAPI + uvicorn + aiosqlite)
│   ├── app/
│   │   ├── main.py                             # FastAPI app, lifecycle, static Admin UI
│   │   ├── config.py                           # Loads runtime/data/config.json + secrets.env
│   │   ├── db.py                               # SQLite migrations & repository layer
│   │   ├── services/
│   │   │   ├── economy.py                      # Unified chat router (!spawn, !fard, !summon, !kesha, !seed, !mimic, !challenge)
│   │   │   ├── bestiary.py                     # Summon march queue, sprint, heat, hall of fame
│   │   │   ├── earnings.py                     # Monthly goal, rollover, top 3 donors
│   │   │   ├── promos.py                       # Timed free promos, 2x points, spend on/off
│   │   │   ├── hero_name.py                    # Hero naming polls & blocklist
│   │   │   └── settings_store.py               # Single source of truth for Companion settings + profiles
│   │   ├── bridges/
│   │   │   ├── game_ws.py                      # Outbound WS client to Game Mod (:5001) + request_id tracker
│   │   │   ├── obs_ws.py                       # Outbound OBS WS v5 (:4455): inv crop, UI actions, scene relay
│   │   │   ├── streamerbot_ws.py               # WS server (/ws/streamerbot): inbound events, outbound chat/TTS
│   │   │   ├── casterlabs_ws.py                # Outbound KOI WS (:8092): TikTok chat, gifts, follows, viewers
│   │   │   ├── viewer_counts.py                # Twitch Helix + YouTube Data API + Casterlabs aggregator
│   │   │   └── companion_ws.py                 # WS server (/ws/companion): state_sync + typed events + F2 edits
│   │   └── routes/
│   │       ├── admin.py                        # /points-config APIs (costs, points, companion settings, profiles)
│   │       ├── streamdeck.py                   # /api/streamdeck/* silent HTTP endpoints
│   │       └── simulator.py                    # /api/debug/simulate offline dry-run event injector
│   ├── web/                                    # Evolved points-config Admin UI + Live Event Inspector + Simulator tab
│   ├── tests/                                  # pytest suite (economy, WS contracts, simulator, DB migration)
│   └── requirements.txt
├── companion/                                  # Replaces "spd-comp3/" (Godot 4)
│   ├── assets/sounds/                          # All bundled SFX (ShatterEvent1, fart-with-reverb, teleport, alerts)
│   └── scripts/
│       ├── hub_client.gd                       # SINGLE WS client replacing 5+ pollers/listeners/file bridges
│       └── companion_audio.gd                  # Plays all Hub-directed SFX on selected output device
├── relay/                                      # Play Along Relay (kept clean; configurable defaults in Stage 2)
├── tools/vod/                                  # Replaces "scripts/" (VOD Whisper/Gemini/Resolve pipeline — Stage 2)
├── stack/                                      # TRACKED blueprints & portable assets (ZERO secrets!)
│   ├── manifest.json                           # Pinned download URLs for OBS 32.2.2, 5 plugins, SB, Speaker.bot, Casterlabs
│   ├── assets/                                 # Stream masks & media copied from external folders (game maks.png, mask inv 1.png, music)
│   ├── obs/                                    # Sanitized New_for_32.json + SPD profile ({{ROOT}}, {{CASTERLABS_AUTH}})
│   ├── streamerbot/                            # Thin 2.0 Streamer.bot export (.sb) — WS client + Speaker.bot Speak
│   ├── speakerbot/                             # Sanitized TTS voice presets
│   └── streamdeck/                             # Reference HTTP button map / exportable profile
├── scripts/
│   ├── setup.ps1                               # Downloads portable apps & 5 OBS plugins into runtime/, hydrates {{ROOT}} & secrets
│   ├── migrate_v1.py                           # One-time importer from v1 repo + current OBS 32.2.2 folder
│   └── launch-stream.ps1                       # Starts entire portable rig in order + Hub crash-restart watchdog
├── docs/                                       # Pruned from 40+ files down to 4 living docs
│   ├── ARCHITECTURE.md
│   ├── QUICKSTART.md
│   ├── COMMANDS.md
│   └── PLAY_ALONG.md
└── runtime/                                    # GITIGNORED: self-contained portable rig on disk
    ├── data/                                   # hub.db, config.json, secrets.env, logs/
    ├── obs-portable/                           # OBS 32.2.2 + 5 plugins (launched with --portable)
    ├── streamerbot/
    ├── speakerbot/
    └── casterlabs/
```

---

## 4. Hub SQLite Schema Overview (`runtime/data/hub.db`)

Replaces ~40 loose `.txt` / `.json` / `.jsonl` / `.lock` files with 9 clean tables:

- **`viewers`**: `(platform, username)` PK, `chat_points`, `donor_points`, `last_activity_ts`, `total_summons`, `sprint_xp`, `heat_xp`
- **`economy_config`**: JSON/key-value pricing (`cost_per_monster.*`, command costs, spawn scaling knobs, donor rate `10 pts/cent`, cooldowns)
- **`active_promos`**: `cost_key`, `free_until_ts`, plus global `double_points_until_ts`, `spend_enabled`, `default_free_minutes`
- **`earnings_events`**: `id`, `month_key (YYYY-MM)`, `platform (youtube|twitch|tiktok|manual)`, `kind`, `donor_name`, `amount_cents`, `meta_json`, `created_ts`
- **`bestiary_state`**: current bar XP/level, sprint timer/leader, heat leader, hall-of-fame records, `summon_events` log
- **`companion_profiles`**: `profile_name` PK, `is_active`, `settings_json`, `updated_ts` (single source of truth for Godot F2 + `/points-config`)
- **`obs_ui_rules`**: inventory crop layout + dynamic UI action rules (replaces `obs_inv_layout.json` + `obs_ui_actions.json`)
- **`counters_state`**: `total_fard`, `nine_challenge_deaths`, `streamer_chat_score`, `hero_name_state`, `session_state`
- **`audit_log`**: structured ring buffer of commands, spawns, donations, and errors (powers the live Admin UI inspector)

---

## 5. Exact Wire Contracts

### A. Hub ↔ Godot Companion (`ws://127.0.0.1:5000/ws/companion`)
- **Hub → Godot:**
  - `state_sync` (sent immediately on connect: settings, active profile, game snapshot, bestiary, earnings, viewer counts, promos, spend state, current OBS scene)
  - `game_snapshot`, `command_pending`, `command_result`
  - `play_sfx` (`{sound_id: "fard" | "summon" | "shatter" | ..., volume_scale}`)
  - `paid_notice`, `welcome_toast`, `tip_toast`
  - `bestiary_update`, `summon_march`, `earnings_update`, `viewer_counts`
  - `obs_scene_changed`, `settings_sync`, `promo_state`, `spend_state`
- **Godot → Hub:**
  - `settings_update` (when tweaked in Godot F2 — persisted to SQLite and echoed to `/points-config`)
  - `profile_select` / `profile_save` / `profile_delete`
  - `earnings_action` (manual goal/reset/add from F2)

### B. Hub ↔ Streamer.bot (`ws://127.0.0.1:5000/ws/streamerbot`)
- **Streamer.bot → Hub:**
  - `chat_message` (`platform`, `username`, `message`, `is_first_words`, `is_mod`, `is_broadcaster`)
  - `donation_event` (`platform`, `kind: superchat|sub|resub|membership|gifted_subs|gifted_membership|cheer`, `username`, `amount_cents`, `count`, `tier`, `months`, `message`)
  - `community_event` (`platform`, `kind: follow|youtube_subscriber|channel_points`, `username`, `reward_title`, `input`)
  - `passive_earn_batch` (`platform`, `usernames[]`)
  - `stream_lifecycle` (`state: online|offline`, `platform`)
- **Hub → Streamer.bot:**
  - `chat_reply` (`platform: twitch|youtube|both`, `text`)
  - `tts_speak` (`text`, optional `voice_alias`) → routed to **Speaker.bot → Speak**

### C. Hub ← Casterlabs Caffeinated (`ws://127.0.0.1:8092/api/plugin/.../realtime`)
- Consumes `KOI_STATICS` → TikTok `viewer_counts` + online/offline state.
- Consumes `KOI` TikTok events → `chat_message` (`!spawn`, `!fard`, `!summon`, etc.), `donation_event` (TikTok gifts → donor points + monthly earnings + Godot `paid_notice` + Speaker.bot TTS via SB WS), and `community_event` (TikTok follows → Godot `welcome_toast`).

### D. Stream Deck → Hub (Silent HTTP on `http://127.0.0.1:5000`)
- `POST /api/streamdeck/promo/free` (`{"cost_key": "cost_per_monster.rat", "minutes": null}`)
- `POST /api/streamdeck/promo/duration` (`{"minutes": 5}`)
- `POST /api/streamdeck/promo/cancel-all`
- `POST /api/streamdeck/spend/toggle` (or `/on`, `/off`)
- `POST /api/streamdeck/profile/{name}` (switch Godot Companion profile)
- `POST /api/streamdeck/debug/give` (replaces `streamdeck_give_item.bat`)

---

## 6. Portable OBS 32.2.2 Manifest & v1 Migration Inventory

### OBS 32.2.2 Plugins (5 Total — `advanced-scene-switcher` dropped)
1. **Aitum Multistream**
2. **Vertical Canvas** (Aitum Vertical)
3. **Source Clone**
4. **jrDockie**
5. **Stream Deck (for OBS Studio)**

### One-Time `scripts/migrate_v1.py` Checklist
1. **Data → `runtime/data/hub.db`:**
   - `Lastest UI/viewer_points.txt` → `viewers`
   - `Lastest UI/points_config.json` → `economy_config`
   - `Lastest UI/monthly_earnings.json` → `earnings_events`
   - `Lastest UI/bestiary_state.json` + `summon_session_counts.json` → `bestiary_state`
   - `Lastest UI/nine_challenge_deaths.json`, `streamer_chat_score.json`, `totalfard.txt`, `hero_name_blocklist.txt` → `counters_state`
   - `Lastest UI/companion_settings_remote.json` (or `user://companion_settings.cfg`) → `companion_profiles`
   - `Lastest UI/obs_inv_layout.json` + `obs_ui_actions.json` → `obs_ui_rules`
2. **External Assets → `stack/assets/` & `companion/assets/sounds/`:**
   - `C:/Users/dalto/Pictures/!Stream Assets/game maks.png` & `mask inv 1.png`
   - `C:/Users/dalto/Documents/My Games/SPD assets/assets/music/`
   - `C:/Users/dalto/Documents/Sounds/fart-with-reverb.mp3` & `C:/Users/dalto/Documents/My Games/SPD assets/assets/sounds/teleport.mp3`
   - Optional review of `mrbeast.png` & the 2 `Videos/Screenshot*.png` references in `New_for_32.json`
3. **OBS Sanitization → `stack/obs/`:**
   - Copies `OBS-Studio-32.2.2-Windows-x64/config/obs-studio/basic/scenes/New_for_32.json` and `basic/profiles/SPD/` (excluding `service.json` stream keys!)
   - Replaces absolute asset paths with `{{ROOT}}/stack/assets/...`
   - Replaces live Casterlabs `authorization=...` tokens with `{{CASTERLABS_AUTH}}`

---

## 7. Staged Side-by-Side Build Roadmap

### Stage 1 — Core Live Stack (Build & Prove on Test Stream)
- **Phase 1: Fork & Clean Skeleton** — Create sibling folder `spd-stream-2.0` forked from your repo (preserving `upstream` remote), remove v1 clutter (`Lastest UI/`, `Streamerbot POST REWORK/`, `.7z`, old docs), add `AGENTS.md` + updated `.cursor/rules/`, configure `.gitignore` for `runtime/`.
- **Phase 2: Stream Hub (`hub/`)** — FastAPI server, SQLite schema, unified economy/bestiary/earnings/promos/settings services, Game WS + OBS WS + Streamer.bot WS + Casterlabs KOI WS + Twitch/YouTube viewer counts + Companion WS + Stream Deck HTTP + evolved `/points-config` Admin UI + **Event Simulator**.
- **Phase 3: One-Time Migrator (`scripts/migrate_v1.py`)** — Import all v1 state into `hub.db`, copy external assets into `stack/assets/` & `companion/assets/sounds/`, sanitize `New_for_32.json` into `stack/obs/`.
- **Phase 4: Godot Companion (`companion/`)** — Replace the 5 input bridges/pollers + local API secrets with single `hub_client.gd`, wire bidirectional F2 ↔ Hub settings sync, and expand `companion_audio.gd` to play all Hub SFX.
- **Phase 5: Thin Streamer.bot + Portable Rig (`stack/` + `scripts/`)** — Build the 2-action Streamer.bot WS export (with Speaker.bot Speak), `stack/manifest.json` (OBS 32.2.2 + 5 plugins + portable apps), `setup.ps1`, and `launch-stream.ps1` (with Hub watchdog).
- **Phase 6: Dry-Run & Test Stream Cutover** — Run automated `pytest` + Event Simulator dry-run across Twitch/YouTube/TikTok/OBS/Stream Deck/Hub-crash-recovery, then run one live test stream.

### Stage 2 — Post-Cutover Polish (Once Live Rig Is Proven)
- **Phase 7: Game WS v2 & Play Along Config Polish** — Ensure every `StreamingServer.java` command echoes `request_id` + structured metadata; make Play Along relay URL / default room configurable instead of hardcoded Dalton defaults.
- **Phase 8: `tools/vod/` & Living Docs** — Move and clean up the post-stream VOD scripts into `tools/vod/`, and finalize the 4 living docs (`ARCHITECTURE.md`, `QUICKSTART.md`, `COMMANDS.md`, `PLAY_ALONG.md`).