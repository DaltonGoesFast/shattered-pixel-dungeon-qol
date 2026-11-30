# Ring of Wealth Farming Guide

Notes for explaining / running an optimal Ring of Wealth (RoW) farm in Shattered Pixel Dungeon. Tuned for a Rogue + Dried Rose AFK setup (ghost outside FOV, noisemaker, sleep).

---

## How Ring of Wealth works

Wear it, kill enemies, get more loot.

### Normal drops
- **+20% enemy drop chance per bonus level**
- A +0 ring is already bonus 1 (+20%)
- A +5 ring is roughly **3×** normal loot chance (`1.2^bonus`)

### Special drops
Separate from normal loot. Kills spend “tries” toward a bonus item:

| Enemy        | Tries |
|--------------|-------|
| Normal       | 1     |
| Miniboss     | 5     |
| Boss         | 15    |

- Counter starts / resets at **0–20**
- Most special drops are **consumables**
- Every **5–10** consumable drops, the next is **equipment** instead

### Upgrades = quality, not frequency
Higher ring level does **not** make special drops more often — it makes them **better**:

- Better consumable tier odds (low → mid → high)
- Equipment guaranteed minimum level: **`(ringLevel + 1) / 2`** (integer divide)
  - Example: +21 RoW → **+11 gear**

---

## Two Rings of Wealth

Typical farms run **two** RoWs.

| Effect                         | Stacking                                      |
|--------------------------------|-----------------------------------------------|
| Loot chance                    | Fully stacks                                  |
| Drop frequency / consumables   | Fully stacks                                  |
| Equipment drop level           | Stronger ring fully; second adds **at most +1 ring’s worth** |

Example: **+21 + +11** → equipment drops at **+12** (not half of 32).

### Maxing a single RoW
Highest practical natural path:

- **+3** natural drop
- **+15** Scrolls of Upgrade → **+18**
- **+3** blacksmith reforge → **+21**

| Setup            | Equip drop level |
|------------------|------------------|
| Single +21       | **+11**          |
| +21 and +11      | **+12**          |

---

## Loot cutoff (when farming dies)

If `hero.lvl > mob.maxLvl + 2`, the enemy drops **nothing** — normal loot, RoW, and Lucky.

EXP already stops one step earlier (`hero.lvl > maxLvl`).

Approximate hero levels where zone mobs stop paying:

| Zone   | Stop around hero lvl |
|--------|----------------------|
| Sewers | 7 (rats) … **11** (late) |
| Prison | 12 … **16**          |
| Caves  | 17 … **19**          |
| City   | 22 … **24**          |
| Halls  | 27 … **29–31**       |

Bosses keep dropping through a normal run. Wraiths / Rippers / similar never drop.

---

## Optimal farming floors

Pattern: **farm where the food mob first appears; leave before the tanky clog mob joins the pool.**

| Floor | Zone   | Why |
|-------|--------|-----|
| **F4** | Sewers | Crabs (meat). Skip grinding early trash. |
| Prison | —      | Usually **not** worth a dedicated farm. |
| **F12** | Caves | First **Spinners** (12.5% Mystery Meat). **No DM-200s yet.** |
| **F17** | City  | First **Monks** (~8.3% Food). **No Golems yet.** Endgame farm. |
| Halls  | —      | Victory lap — not needed if F17 is done. |

### Spawn table detail

**Caves**
- F11: bats / brutes / shaman — no food
- **F12:** + Spinner, still no DM-200
- F13+: DM-200s clog spawns / fights

**City (Metro)**
- F16: ghouls / elementals / warlocks — no rations
- **F17:** + Monk, still no Golem
- F18+: Golems — tanky, often need manual clears

---

## Optimal trinket: Dimensional Sundial

Uses your **real-world clock**.

| Time (real life) | Effect |
|------------------|--------|
| **Night 8pm–8am** | Faster enemy spawns |
| Day 8am–8pm      | *Slower* spawns |

Night spawn bonus by trinket level:

| Level | Night bonus |
|-------|-------------|
| +0    | +25%        |
| +1    | +50%        |
| +2    | +75%        |
| +3    | **+100%**   |

Farm at night (or change system clock). More kills → more RoW rolls.

---

## Optimal floor feeling: Dark

**Dark** feeling cuts respawn cooldown to **2/3** (50 → ~33 turns) → **1.5×** spawn rate.

Vision is worse (no free torch on dark floors anymore). Fine for a camped F17 AFK farm.

**Stacked with +3 Sundial at night:** about **3×** normal respawn speed.

Always aim for **Dark F17** for the endgame farm.

---

## Hidden gardens (F17 camping bonus)

Locked **garden** special rooms (and secret gardens) are filled with a **Foliage** aura. Stand in it and you get **Shadowmelded** (`Shadows`):

- **Invisibility** — enemies can’t attack or follow you (breaks if something walks adjacent, or if you leave / fight)
- **Slower hunger** — hunger gains at **2/3** normal rate (`1.5×` delay) → food lasts longer on long AFK farms

**Why it’s great on F17:** park yourself in the garden (sleep), ghost + noisemaker farm elsewhere. You’re hidden off the fight and burning less food while RoW ticks. Locked gardens need an iron key; worth holding one when hunting for the farm floor.

---

## Lucky enchantment

Side hustle on the **same consumable pool** as RoW — not a second ring.

- Proc chance ≈ **`(weaponLevel + 4) / (weaponLevel + 40)`** (~10% at +0, ~30% at +11/+12)
- Only the **last hit before death** counts; a failed swing wipes a successful proc
- Drop quality is fixed low-tier (~80% low / 20% mid) — **does not** use your +21 RoW level
- **No equipment** from Lucky
- Same overlevel cutoff as RoW

On the ghost farm, Lucky is free extra consumables on top of RoW.

---

## Optimal AFK setup (Rogue)

1. **Dried Rose** ghost parked **outside FOV**
2. **Noisemaker** behind the ghost to pull enemies
3. Hero **sleeps**
4. Ghost holds a **Lucky**-enchanted max RoW weapon

### Why Rogue
- **Enhanced Rings** (T3): using an artifact buffs your rings by **+1** for **3 / 6 / 9** turns at +1/+2/+3. Poke the cloak (or rose) → temporary stronger RoW while the ghost farms.
- **Thief’s Intuition**: rings ID on equip / type on pickup — built for dual-RoW sorting.
- **Light Cloak** (optional): use the Cloak of Shadows **while unequipped** (25/50/75% recharge at +1/+2/+3). Keep Rose + two rings on, and manually cloak when you want Enhanced Rings procs or a safety fade.

### Scroll of Metamorphosis — T1 equip ID
Metamorph **other classes’ T1 intuition** so RoW gear IDs on equip:

| Talent (take at +2)        | On equip ID        |
|----------------------------|--------------------|
| **Adventurer’s Intuition** | Weapons            |
| **Veteran’s Intuition**    | Armor              |
| **Thief’s Intuition**      | Rings (Rogue already has this) |

Goal: slap on farmed drops and know what they are without burning Identify scrolls.

### Weapon choice
- Ignore Runic Blade (Duelist ability weapon)
- Give the ghost the highest DPS melee it can equip
- Ghost STR at +10 rose = **18** (`13 + level/2`) — a +11/+12 **Greataxe** is usable (~16 STR)
- Prefer **Speed augment** (not Damage): if the ghost already one-shots F17 trash, Speed = more kills/hour
- Damage augment only mattered for manual multi-hit Lucky consistency — not this AFK loop

---

## Warning: don’t transmute / recycle junk artifacts

RoW equipment drops can include **artifacts**. The dungeon only has a limited artifact deck.

- Finding or generating an artifact **removes it from the pool**
- **Transmuting** an artifact rolls another from what’s left
- When the deck is empty, transmute (and further “artifact” generation) just gives a **ring** — at most **+2**, even from a fully upgraded artifact

**Don’t burn unwanted artifacts into rings hoping to hit Dried Rose / Hourglass / etc.**  
You’re deleting remaining artifact rolls. **Wait for the artifact you want to drop naturally** (or from RoW) instead of recycling extras.

Once the deck is gone, farmed “artifact” slots are just more rings — fine for dual-RoW, bad if you still needed a key artifact for the setup.

---

## Challenges

| Challenge            | Verdict | Why |
|----------------------|---------|-----|
| **Into Darkness**    | Optional | Shorter FOV helps keep ghost off-screen. Not required for spawn rate (that’s Dark *feeling*). |
| **Swarm Intelligence** | Optional | Noisemaker already aggros; Swarm can also beckon packs **to the ghost** when they see it. Mild plus. |
| **Hostile Champions** | **Off** | Champions / Giants break AFK — manual clears. |
| **Forbidden Runes**   | **Off** | Removes half the SoUs → weaker RoW and ghost weapon. Caps the farm. |
| **Badder Bosses**     | Optional on | Doesn’t hurt F17 farming; makes the end-of-run / Doom Slayer bosses better. |

---

## Mod note: chat `!row` virtual levels

Unrelated to vanilla farming, but for this mod’s stream command the virtual RoW level by depth is:

| Zone   | Depths | Virtual RoW |
|--------|--------|-------------|
| Sewers | 1–5    | +1          |
| Prison | 6–10   | +3          |
| Caves  | 11–15  | +5          |
| City   | 16–20  | +7          |
| Halls+ | 21+    | +10         |

---

## Short video outline

1. **RoW basics** — loot chance + special drops; upgrades = quality; gear ≈ half ring level
2. **Two rings** — stack loot; gear almost only from the stronger ring
3. **Farm floors** — F4 → skip Prison grind → F12 → **Dark F17**; Halls is a victory lap
4. **Why those floors** — food mob in, clog mob out (Spinner before DM-200, Monk before Golem)
5. **Sundial + Dark** — real-night spawns + faster respawns
6. **Garden camp** — Foliage = invis + 2/3 hunger; sleep in garden while ghost farms
7. **Rogue AFK** — rose ghost, noisemaker, sleep, Lucky Greataxe (Speed)
8. **Why Rogue** — Enhanced Rings; Light Cloak optional for unequipped cloak use
9. **Metamorph T1** — Adventurer’s + Veteran’s for weapon/armor ID on equip
10. **Challenges** — Darkness/Swarm optional; Champions & Forbidden Runes off; Badder Bosses for the finale
11. **Don’t transmute junk artifacts** — deck is limited; empty deck = rings only. Wait for the artifact you need.
