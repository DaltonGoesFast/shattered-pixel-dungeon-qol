# SPD Stream Ecosystem 2.0 — Commands & Stream Deck Reference

All viewer commands across **Twitch**, **YouTube**, and **TikTok** are routed through one unified engine in Stream Hub ([`hub/app/services/economy.py`](../hub/app/services/economy.py) & [`hub/app/services/bestiary.py`](../hub/app/services/bestiary.py)).

- **Twitch & YouTube** enter via Streamer.bot (`/ws/streamerbot`) and receive chat replies (`chat_reply`).
- **TikTok** enters via Casterlabs KOI WS (`:8092`) and uses the **exact same economy, Bestiary, and TTS pipeline**, except chat replies are suppressed (KOI is read-only; visual confirmations & SFX play on the Godot Companion overlay).

---

## 1. Point Earning, Caps, Banking & Multipliers

Default values come from `DEFAULT_ECONOMY_CONFIG` in [`hub/app/db.py`](../hub/app/db.py) and are live-editable in `/points-config`:

| Mechanic | Default | Notes |
|---|---|---|
| **Chat message earn** | `5` pts / message | `20s` per-user cooldown (`chat_cooldown_sec`), also `20s` passive batch cooldown (`passive_cooldown_sec`) |
| **First words bonus** | `50` pts | Granted once per stream on a viewer's first message (`first_words_bonus`); triggers welcome toast + chime |
| **Chat point cap** | `1000` pts | Maximum chat-point balance (unless user is in `chat_cap_exempt_users`). Chat points reset after stream end auto-bank |
| **Manual `!bank` rate** | `10%` (`0.1`) | Converts chat points into permanent **donor points** (never expire) |
| **Auto-bank on stream end** | `5%` / `10%` members | Non-members convert `5%` (`bank_ratio_auto`); subs/members convert `10%` (`bank_ratio_auto_member`), debounced by `reset_debounce_hours` (`4.0h`) |
| **Paid donations / gifts** | `10` donor pts / USD cent | e.g. `$1.00` = `1000` base donor points (`donor_points_per_cent`) |
| **Chat earn multipliers** | Up to **8×** | Global 2× (`!doublepoints` / `!fard` / Stream Deck) × Bestiary Heat Leader 2× × Sub/Member 2× |
| **Donation multipliers** | Up to **4×** | Uses the same three 2× sources, capped by `donation_multiplier_cap` (`4`) |
| **Spending order & refunds** | Chat pts first, then donor | Points are reserved up front and automatically refunded if the Game WS command fails or disconnects |
| **Death cost inflation** | Off (`false`) | When `death_cost_inflation_enabled` is enabled, non-exempt paid commands scale by `1.5^deaths` until a boss is slain |

---

## 2. Economy & Utility Commands

| Command | Aliases | Cost | Description |
|---|---|---|---|
| `!points` | — | Free | Shows your `Chat` points (with cap), permanent `Donor` points, and Bestiary `sprint` / `heat` XP |
| `!bank [all \| <amount>]` | — | Free | Converts all (or `<amount>`) chat points into permanent donor points at the live bank ratio (`10%` default) |
| `!toppoints` | `!leaderboard` | Free | Displays the top 3 viewers by donor points |
| `!givepoints <amount> <user>` | — | Free | Transfers points (spends chat first, then donor) to `<user>` up to their chat cap |
| `!economy` | `!reminder` | Free | Replies with live earn rate, cooldown, chat cap, and `!bank` conversion percentage |
| `!help` | `!commands` | Free | Replies with the live chat cap and `commands_doc_url` |
| `!doublepoints <1-120>` | `!2x` | Free *(Mod / Broadcaster)* | Activates global **2× points** for `1–120` minutes |

---

## 3. Free Fun, Bestiary & Stream Info Commands

| Command | Aliases | Cooldown / Limit | Description |
|---|---|---|---|
| `!fard` | — | Once per stream / viewer | Plays `fard` SFX, increments `total_fard`, and extends global **2× points** (`+3` min regular, `+6` min sub/member) |
| `!summon [monster]` | — | `60s` per viewer | Marches an unlocked monster across Main & Vertical Godot overlays, adds co-op **Bar XP**, **Sprint XP**, and rolling **Heat XP**. Omit `[monster]` for a random unlocked mob |
| `!bestiary` | `!summonlevel` | Free | Shows current Bestiary level, zone, bar XP/threshold, unlocked monsters, and your Sprint/Heat XP |
| `!topsummoner` | — | Free | Shows the current Bestiary **Sprint** leader (among viewers not yet crowned this stream) and their XP lead |
| `!sprint` | — | Free | Shows Sprint leader plus your personal rank and Sprint XP |
| `!heat` | `!hot` | Free | Shows the rolling **Heat** leader (earns personal **2×** point gains; `heat_window_sec` = `1200s` / 20 min default) and your Heat XP |
| `!summonhall` | — | Free | Lists the Bestiary Hall of Fame sprint winners for this stream |
| `!mysummons` | — | Free | Shows your summon count, Sprint XP, and Heat XP this stream |
| `!kesha` | — | `60s` global / `600s` user | Plays `teleport` SFX and shows a `KESHA!` toast on the Companion overlay |
| `!mimic` | `!tooth` | Free | Checks live `game_snapshot` for Mimic Tooth; plays `teleport` SFX if active |
| `!seed` | — | Free | Replies with the current dungeon seed |
| `!challenge` | `!challenges` | Free | Replies with active dungeon challenges (or `All Challenges Active (9 Challenges)`) |
| `!pact` | `!pacts` | Free | Replies with active Run Pacts (or `All Pacts Active (16 Pacts)`) |
| `!catchup` | — | Free | Replies with the active Play Along catch-up checkpoint (Goo, Tengu, DM-300, or Dwarf King) |
| `!name <hero_name>` | `!hero` | Free | Enters a hero name (1–12 chars, `A-Z 0-9 ' -`, blocklist-filtered) into the post-Goo naming poll pot |

### Bestiary Progression & Shatter Events

- **Shared XP Bar:** Every `!summon` adds `max(2, monster_base_cost // 5)` XP (scaled by `summon_exp_multiplier`). Paid in-game commands also contribute `max(2, cost // 5)` to the **co-op Bar XP only** (not Sprint or Heat; free promos add `0`). Per-viewer contribution per level is capped at `25%` (`per_user_bar_cap_fraction`).
- **Level Unlocks (`DEFAULT_ECONOMY_CONFIG.bestiary_config.levels`):**
  1. **Sewers** (`1200` XP, 5 pips): `rat`, `albino`, `snake`, `gnoll`, `crab`, `slime`, `swarm`
  2. **Prison** (`2000` XP, 7 pips): `skeleton`, `dm100`, `guard`, `necromancer`, `thief`
  3. **Caves** (`5000` XP, 7 pips): `bat`, `brute`, `shaman`, `spinner`
  4. **Metro** (`8000` XP, 8 pips): `ghoul`, `elemental`, `warlock`, `monk`, `golem`
  5. **Halls** (`12000` XP, 10 pips): `eye`, `scorpio`, `succubus`
- **Sprint Rewards:** Leveling up (or looping Halls) crowns the top eligible Sprint earner (`100` / `200` / `300` / `400` / `500` donor pts by level; max one crown per viewer per stream).
- **Shatter Events:** Triggered on bar pips, level-ups, and Halls loops (when spending is enabled) — grants `60s` of **FREE** `!spawn <zone_mob>` (1% jackpot for `eye`/`scorpio`) plus a chance at a free chaos sidecar (`!plant`, `!debuff`, `!corruptally`, `!trap`, `!gas`, `!bomb`, `!wand`, `!hex`, `!degrade`, `!sabotage`, `!curse`, `!scroll`, `!transmute`, `!dew`, `!bee`, `!ward`).

---

## 4. Paid In-Game Spend Commands

All default costs below come from `DEFAULT_ECONOMY_CONFIG` (`hub/app/db.py`) and can be customized live in `/points-config` or temporarily made free via promos / Shatter Events.

| Command | Aliases | Default Cost | Game Command | Description |
|---|---|---|---|---|
| `!spawn <monster>` | — | Varies (zone-scaled) | `spawn` | Spawns `<monster>` near the hero (50% off when deeper than native depth; +0%/+20%/+40% chapter surcharge when shallower) |
| `!champion <monster>` | — | `2×` zone-adjusted `!spawn` | `champion` | Spawns a random Champion variant of `<monster>` |
| `!gold <1-100>` | — | `5` / gold (default `5` gold) | `gold` | Drops `<amount>` gold near the hero |
| `!curse` | — | `100 × 2^(cursed_equipped)` | `curse` | Curses a random equipped item (`weapon`, `armor`, `ring`, `artifact`, or `misc`; class-kit duration `100` turns default) |
| `!wand [tier]` | — | `75` | `wand` | Triggers a cursed wand effect (`common`, `uncommon`, `rare`, `veryrare` / `very_rare`, or weighted random if omitted) |
| `!gas` | — | `75` | `gas` | Releases a random dungeon gas |
| `!scroll` | — | `100` | `scroll` | Triggers a random scroll (including exotic chance) |
| `!trap` | — | `50` | `trap` | Places a random visible trap 1–4 tiles from the hero |
| `!plant` | — | `30` | `plant` | Plants a random seed near the hero (fails under Barren Land) |
| `!bomb` | — | `75` | `bomb` | Drops a random lit bomb 1–4 tiles from the hero |
| `!transmute` | — | `150` | `transmute` | Transmutes a random transmutable item in bag or equipped |
| `!bee` | — | `40` | `summon_bee` | Summons an allied bee next to the hero |
| `!ward` | — | `9` | `ward` | Summons or upgrades a ward near the hero (scales by chapter) |
| `!buff` | — | `40` | `buff` | Applies a random positive buff to the hero |
| `!debuff` | — | `40` | `debuff` | Applies a random debuff to the hero |
| `!heal` | — | `25` | `heal` | Heals the hero (~15% HP) |
| `!cleanse` | — | `25` | `cleanse` | Removes one random debuff |
| `!dew` | — | `5` | `dew` | Drops a dewdrop near the hero |
| `!corruptally` | — | `40` | `corrupt_ally` | Summons a corrupted ally from the current biome |
| `!hex` | — | `75` | `hex` | Applies Hex to the hero |
| `!degrade` | — | `75` | `degrade` | Applies Degrade to the hero |
| `!sabotage` | — | `75` | `sabotage` | Strips one random visible positive buff |
| `!row` | — | `100` | `ring_of_wealth` | Drops Ring of Wealth bonus loot near the hero |

*Note:* Commands marked exempt from death cost inflation (`death_cost_inflation_enabled`) are `!heal`, `!bee`, `!ward`, `!row`, `!corruptally`, `!buff`, `!cleanse`, and `!dew`.

### Base Monster Costs (`cost_per_monster` & `NATIVE_DEPTH`)

| Monster | Base Cost | Native Depth | Bestiary Unlock |
|---|---|---|---|
| `rat` | `5` | `1` (Sewers) | Lv 1 (Sewers) |
| `albino` | `50` | `1` (Sewers) | Lv 1 (Sewers) |
| `snake` | `10` | `1` (Sewers) | Lv 1 (Sewers) |
| `gnoll` | `10` | `2` (Sewers) | Lv 1 (Sewers) |
| `crab` | `15` | `3` (Sewers) | Lv 1 (Sewers) |
| `swarm` | `15` | `3` (Sewers) | Lv 1 (Sewers) |
| `slime` | `15` | `4` (Sewers) | Lv 1 (Sewers) |
| `thief` | `20` | `4` (Sewers) | Lv 2 (Prison) |
| `skeleton` | `20` | `6` (Prison) | Lv 2 (Prison) |
| `dm100` | `20` | `7` (Prison) | Lv 2 (Prison) |
| `guard` | `25` | `7` (Prison) | Lv 2 (Prison) |
| `necromancer` | `25` | `8` (Prison) | Lv 2 (Prison) |
| `bat` | `30` | `11` (Caves) | Lv 3 (Caves) |
| `brute` | `30` | `11` (Caves) | Lv 3 (Caves) |
| `shaman` | `35` | `11` (Caves) | Lv 3 (Caves) |
| `spinner` | `25` | `12` (Caves) | Lv 3 (Caves) |
| `ghoul` | `40` | `14` (Caves) | Lv 4 (Metro) |
| `elemental` | `40` | `16` (Metro) | Lv 4 (Metro) |
| `warlock` | `45` | `16` (Metro) | Lv 4 (Metro) |
| `monk` | `50` | `17` (Metro) | Lv 4 (Metro) |
| `golem` | `50` | `18` (Metro) | Lv 4 (Metro) |
| `succubus` | `60` | `19` (Metro) | Lv 5 (Halls) |
| `eye` | `70` | `21` (Halls) | Lv 5 (Halls) |
| `scorpio` | `80` | `23` (Halls) | Lv 5 (Halls) |

---

## 5. Stream Deck Silent HTTP Actions (`http://127.0.0.1:5000/api/streamdeck/*`)

Implemented in [`hub/app/routes/streamdeck.py`](../hub/app/routes/streamdeck.py) and cataloged in [`stack/streamdeck/buttons.json`](../stack/streamdeck/buttons.json). All endpoints use `Content-Type: application/json` and return `{"ok": true, "data": ...}` on HTTP `200` (or `{"ok": false, "error": ...}` on `400`/`404`/`503`).

| Method & Endpoint | JSON Body | Effect |
|---|---|---|
| `GET /api/streamdeck/state` | *(none)* | Returns `spend_enabled`, `active_profile`, `default_free_minutes`, `active_promos`, `double_points`, and bridge `connections` |
| `POST /api/streamdeck/promo/free` | `{"cost_key": "cost_per_monster.rat", "minutes": null, "announce": false, "tts": false}` | Activates a timed free promo (`minutes: null` uses `default_free_minutes`); broadcasts `promo_state` and optional chat/TTS announcement |
| `POST /api/streamdeck/promo/duration` | `{"minutes": 5}` | Updates `default_free_minutes` (`1–1440`) and broadcasts `promo_state` |
| `POST /api/streamdeck/promo/cancel-all` | `{}` | Clears all active free promos and broadcasts `promo_state` |
| `POST /api/streamdeck/spend/toggle` | `{}` | Toggles `spend_enabled` and broadcasts `spend_state` |
| `POST /api/streamdeck/spend/on` | `{}` | Enables spending and broadcasts `spend_state` |
| `POST /api/streamdeck/spend/off` | `{}` | Pauses spending and broadcasts `spend_state` |
| `POST /api/streamdeck/profile/{name}` | `{}` | Switches active Companion profile and broadcasts `settings_sync` (`source: "streamdeck"`) |
| `POST /api/streamdeck/double-points` | `{"action": "start" \| "extend" \| "stop", "minutes": 5}` | Starts, extends, or stops the global 2× points timer and broadcasts `promo_state` |
| `POST /api/streamdeck/sfx` | `{"sound_id": "fard", "volume_scale": 1.0, "force": false}` | Broadcasts `play_sfx` to Godot `CompanionAudio` |
| `POST /api/streamdeck/debug/give` | `{"item": "PlateArmor", "quantity": 1, "level": 3}` | Dispatches `streamer_give_item` to Game WS |
| `POST /api/streamdeck/debug/{action}` | `{}` or action payload (`{"level": 10}`, `{"depth": 6}`, `{"buff": "Haste", "duration": 50}`, `{"debuff": "...", "duration": ...}`) | Dispatches `streamer_*` Game WS commands for `heal-all`, `give-bags`, `identify-all`, `reveal-map`, `goto-stairs-down`, `goto-stairs-up`, `set-level`, `goto-floor`, `buff`, `debuff` |
