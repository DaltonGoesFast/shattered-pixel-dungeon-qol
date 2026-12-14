# Chat Commands — Shatter the Streamer (2.0)

> [!NOTE]
> **Full 2.0 Reference:** See [docs/COMMANDS.md](docs/COMMANDS.md) for the complete, authoritative command tables, default Hub SQLite costs, Bestiary progression & Shatter Events, and Stream Deck HTTP endpoints.

**Shatter the Streamer** lets **Twitch**, **YouTube**, and **TikTok** viewers earn points by chatting and spend them on spawns, curses, scrolls, buffs, and traps in real time through the **Stream Hub** (`hub/`).

- **Earn points:** `5` pts per chat message (`20s` cooldown), `50` pts one-time First Words bonus, default chat cap `1000`. Use **`!bank`** to save `10%` into permanent **donor points**.
- **Stackable multipliers:** Global `2×` (`!doublepoints` / `!fard`) × Bestiary Heat leader (`!heat`) × Sub/Member (`2×`), up to **8×** on chat earn and **4×** on donations (`10` donor pts per USD cent).
- **Bestiary (`!summon`):** Free monster marches fill the co-op XP bar across Sewers → Prison → Caves → Metro → Halls, unlocking spawns, Sprint donor purses, and `60s` **Shatter Events** (free `!spawn` + chaos sidecar).

---

## Quick Command Summary

### Free & Bestiary Commands
- **`!points`** — Chat balance/cap, Donor balance, Sprint & Heat XP
- **`!bank [all | <amount>]`** — Convert chat points to permanent donor points (`10%`)
- **`!givepoints <amount> <user>`** — Gift points to another viewer
- **`!toppoints`** / **`!leaderboard`** — Top 3 donor-point holders
- **`!economy`** / **`!help`** — Live earn rate, cap, and command doc link
- **`!fard`** — Once per stream: SFX + extends global `2×` points (`+3m` regular, `+6m` sub/member)
- **`!summon [monster]`** — `60s` cooldown: march a monster on the Companion overlay (`!bestiary`, `!sprint`, `!topsummoner`, `!heat`, `!summonhall`, `!mysummons`)
- **`!kesha`** / **`!mimic`** / **`!seed`** / **`!challenge`** / **`!pact`** / **`!catchup`** — Stream alerts & live run info
- **`!name <hero_name>`** — Submit a name for the post-Goo hero-name poll
- **`!doublepoints <1-120>`** *(Mod / Broadcaster)* — Activate global `2×` points

### Paid In-Game Commands (Default Costs)
- **`!spawn <monster>`** (`5`–`80` base, zone-scaled: `50%` deeper, `+0%/+20%/+40%` shallower) · **`!champion <monster>`** (`2×` `!spawn`)
- **`!gold <1-100>`** (`5`/gold) · **`!curse`** (`100 × 2^cursed`) · **`!wand [tier]`** (`75`)
- **`!dew`** (`5`) · **`!ward`** (`9`) · **`!heal`** (`25`) · **`!cleanse`** (`25`) · **`!plant`** (`30`) · **`!bee`** (`40`) · **`!buff`** (`40`) · **`!debuff`** (`40`) · **`!corruptally`** (`40`) · **`!trap`** (`50`) · **`!gas`** (`75`) · **`!bomb`** (`75`) · **`!hex`** (`75`) · **`!degrade`** (`75`) · **`!sabotage`** (`75`) · **`!scroll`** (`100`) · **`!row`** (`100`) · **`!transmute`** (`150`)

For the full 24-monster table, Streamer.bot / Casterlabs routing, and Stream Deck HTTP endpoints, see **[docs/COMMANDS.md](docs/COMMANDS.md)**.
