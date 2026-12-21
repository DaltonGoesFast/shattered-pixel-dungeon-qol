"""SQLite 9-table schema, initialization, and async repository layer for Stream Hub 2.0.

Tables:
  1. viewers             (platform, username_lower) PK
  2. economy_config      key PK -> value_json
  3. active_promos       cost_key PK -> free_until_ts, meta_json
  4. earnings_events     id PK, event_id UNIQUE, month_key, platform, kind, donor_name, amount_cents, meta_json, created_ts
  5. bestiary_state      key PK -> value_json
  6. companion_profiles  profile_name PK -> is_active, revision, settings_json, updated_ts
  7. obs_ui_rules        rule_key PK -> config_json
  8. counters_state      key PK -> value_json
  9. audit_log           id PK, ts, category, source, event_type, platform, username, summary, payload_json
"""
from __future__ import annotations

import copy
import datetime
import json
import sqlite3
import time
from pathlib import Path
from typing import Any, Optional

import aiosqlite

SCHEMA_SQL: str = """
PRAGMA journal_mode = WAL;
PRAGMA foreign_keys = ON;
PRAGMA busy_timeout = 5000;

CREATE TABLE IF NOT EXISTS viewers (
    platform TEXT NOT NULL,
    username_lower TEXT NOT NULL,
    username TEXT NOT NULL,
    chat_points INTEGER NOT NULL DEFAULT 0,
    donor_points INTEGER NOT NULL DEFAULT 0,
    last_activity_ts INTEGER NOT NULL DEFAULT 0,
    total_summons INTEGER NOT NULL DEFAULT 0,
    sprint_xp INTEGER NOT NULL DEFAULT 0,
    heat_xp INTEGER NOT NULL DEFAULT 0,
    role TEXT NOT NULL DEFAULT '',
    PRIMARY KEY (platform, username_lower)
);

CREATE TABLE IF NOT EXISTS economy_config (
    key TEXT PRIMARY KEY,
    value_json TEXT NOT NULL,
    updated_ts INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS active_promos (
    cost_key TEXT PRIMARY KEY,
    free_until_ts INTEGER NOT NULL DEFAULT 0,
    meta_json TEXT NOT NULL DEFAULT '{}',
    updated_ts INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS earnings_events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    event_id TEXT UNIQUE,
    month_key TEXT NOT NULL,
    platform TEXT NOT NULL,
    kind TEXT NOT NULL,
    donor_name TEXT NOT NULL DEFAULT '',
    amount_cents INTEGER NOT NULL DEFAULT 0,
    meta_json TEXT NOT NULL DEFAULT '{}',
    created_ts INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_earnings_month ON earnings_events(month_key);
CREATE INDEX IF NOT EXISTS idx_earnings_created ON earnings_events(created_ts DESC);

CREATE TABLE IF NOT EXISTS bestiary_state (
    key TEXT PRIMARY KEY,
    value_json TEXT NOT NULL,
    updated_ts INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS companion_profiles (
    profile_name TEXT PRIMARY KEY,
    is_active INTEGER NOT NULL DEFAULT 0,
    revision INTEGER NOT NULL DEFAULT 1,
    settings_json TEXT NOT NULL DEFAULT '{}',
    updated_ts INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS obs_ui_rules (
    rule_key TEXT PRIMARY KEY,
    config_json TEXT NOT NULL DEFAULT '{}',
    updated_ts INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS counters_state (
    key TEXT PRIMARY KEY,
    value_json TEXT NOT NULL,
    updated_ts INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS audit_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ts INTEGER NOT NULL,
    category TEXT NOT NULL,
    source TEXT NOT NULL DEFAULT '',
    event_type TEXT NOT NULL DEFAULT '',
    platform TEXT NOT NULL DEFAULT '',
    username TEXT NOT NULL DEFAULT '',
    summary TEXT NOT NULL DEFAULT '',
    payload_json TEXT NOT NULL DEFAULT '{}'
);
CREATE INDEX IF NOT EXISTS idx_audit_ts ON audit_log(ts DESC);
"""

# ---------------------------------------------------------------------------
# Authoritative defaults (preserved from v1 Lastest UI/)
# ---------------------------------------------------------------------------

DEFAULT_ECONOMY_CONFIG: dict[str, Any] = {
    "cost_per_gold": 5,
    "cost_per_curse": 100,
    "cost_per_gas": 75,
    "cost_per_scroll": 100,
    "cost_per_trap": 50,
    "cost_per_bomb": 75,
    "cost_per_transmute": 150,
    "cost_per_ally_bee": 40,
    "cost_per_ward": 9,
    "cost_per_buff": 40,
    "cost_per_debuff": 40,
    "cost_per_wand": 75,
    "cost_per_heal": 25,
    "cost_per_cleanse": 25,
    "cost_per_dew": 5,
    "cost_per_plant": 30,
    "cost_per_hex": 75,
    "cost_per_degrade": 75,
    "cost_per_sabotage": 75,
    "cost_per_corrupt_ally": 40,
    "cost_per_ring_of_wealth": 100,
    "default_monster_cost": 100,
    "cost_per_monster": {
        "rat": 5,
        "albino": 50,
        "snake": 10,
        "gnoll": 10,
        "crab": 15,
        "slime": 15,
        "swarm": 15,
        "thief": 20,
        "skeleton": 20,
        "bat": 30,
        "brute": 30,
        "shaman": 35,
        "spinner": 25,
        "dm100": 20,
        "guard": 25,
        "necromancer": 25,
        "ghoul": 40,
        "elemental": 40,
        "warlock": 45,
        "monk": 50,
        "golem": 50,
        "succubus": 60,
        "eye": 70,
        "scorpio": 80,
    },
    "command_allowed_roles": {},
    "points_per_message": 5,
    "chat_cooldown_sec": 20,
    "passive_cooldown_sec": 20,
    "cooldown_bypass_users": ["DaltonGoesFast"],
    "chat_cap_exempt_users": ["bob"],
    "first_words_bonus": 50,
    "chat_point_cap": 1000,
    "bank_ratio_manual": 0.1,
    "bank_ratio_auto": 0.05,
    "bank_ratio_auto_member": 0.1,
    "donation_multiplier_cap": 4,
    "donor_points_per_cent": 10,
    "reset_debounce_hours": 4.0,
    "curse_class_kit_duration_turns": 100,
    "death_cost_inflation_enabled": False,
    "play_along_rewards": {
        "enabled": True,
        "boss_ignore_chat_cap": False,
        "boss_goo_pts": 100,
        "boss_tengu_pts": 150,
        "boss_dm300_pts": 300,
        "boss_king_pts": 500,
        "boss_yog_pts": 700,
        "victory_donor_pts": 50,
        "kill_rewards_enabled": True,
        "kill_donor_per_exp": 1.0,
    },
    "play_along_catchup": {
        "enabled": True,
        "exp_rewards_after_first_floor": True,
        "once_per_session": True,
        "allow_artifacts": False,
        "all_regions_bonus_items": "",
        "goo": {"spawn_floor": 6, "level": 7, "str": 13, "sou": 2, "weapon_tier": 2, "armor_tier": 2, "bonus_items": ""},
        "tengu": {"spawn_floor": 11, "level": 12, "str": 15, "sou": 2, "weapon_tier": 3, "armor_tier": 3, "bonus_items": ""},
        "dm300": {"spawn_floor": 16, "level": 17, "str": 17, "sou": 2, "weapon_tier": 4, "armor_tier": 4, "bonus_items": ""},
        "king": {"spawn_floor": 21, "level": 22, "str": 19, "sou": 3, "weapon_tier": 5, "armor_tier": 5, "bonus_items": ""},
    },
    "spawn_scale": {
        "overall_power": 0.8,
        "early_hp_min": 0.25,
        "late_hp_min": 0.15,
        "scorpio_hp_min": 0.15,
        "early_sewers_dmg_mult": 1.0,
        "late_sewers_dmg_mult": 0.35,
        "early_sewers_dmg_floor": 0.05,
        "late_sewers_dmg_floor": 0.08,
        "prison_plus_dmg_floor": 0.15,
        "early_dr_mult": 0.7,
        "late_dr_mult": 0.4,
        "dr_floor": 0.15,
        "min_one_damage_vs_hero": True,
        "sewers_one_damage_cap": False,
        "eye_gaze_hero_ht_frac": 0.75,
        "paralysis_enabled": True,
        "paralysis_turns_gap_1": 1,
        "paralysis_turns_gap_2": 2,
        "paralysis_turns_gap_3": 3,
        "paralysis_turns_gap_4": 4,
        "xp_sewers": 2,
        "xp_prison": 5,
        "xp_caves": 8,
        "xp_city": 11,
        "xp_halls": 12,
    },
    "bestiary_config": {
        "summon_exp_multiplier": 1.0,
        "heat_window_sec": 1200,
        "sprint_donor_reward": 100,
        "sprint_donor_reward_per_level": 100,
        "per_user_bar_cap_fraction": 0.25,
        "repeat_mob_diminishing": False,
        "soft_floor": {
            "enabled": True,
            "board": "sprint_eligible",
            "top_n": 3,
            "bonus": 0.25,
            "min_unique_summoners": 10,
            "exclude_users": ["DaltonGoesFast", "DaltonGoesSlow"],
            "apply_to_bar": True,
            "apply_to_sprint": True,
            "apply_to_heat": True,
        },
        "shatter_event": {
            "enabled": True,
            "duration_sec": 60,
            "jackpot_chance": 0.01,
            "sidecar_chance_by_level": {"1": 0.8, "2": 0.88, "3": 0.94, "4": 0.98, "5": 1.0},
            "rat_max_fraction": 0.25,
            "helpful_max_fraction": 0.25,
            "hostile_keys": [
                "cost_per_plant",
                "cost_per_debuff",
                "cost_per_corrupt_ally",
                "cost_per_trap",
                "cost_per_gas",
                "cost_per_bomb",
                "cost_per_wand",
                "cost_per_hex",
                "cost_per_degrade",
                "cost_per_sabotage",
                "cost_per_curse",
                "cost_per_scroll",
                "cost_per_transmute",
            ],
            "helpful_keys": [
                "cost_per_dew",
                "cost_per_ally_bee",
                "cost_per_ward",
            ],
        },
        "levels": [
            {
                "level": 1,
                "zone": "Sewers",
                "bar_threshold": 1200,
                "pip_count": 5,
                "monsters": ["rat", "albino", "snake", "gnoll", "crab", "slime", "swarm"],
            },
            {
                "level": 2,
                "zone": "Prison",
                "bar_threshold": 2000,
                "pip_count": 7,
                "monsters": ["skeleton", "dm100", "guard", "necromancer", "thief"],
            },
            {
                "level": 3,
                "zone": "Caves",
                "bar_threshold": 5000,
                "pip_count": 7,
                "monsters": ["bat", "brute", "shaman", "spinner"],
            },
            {
                "level": 4,
                "zone": "Metro",
                "bar_threshold": 8000,
                "pip_count": 8,
                "monsters": ["ghoul", "elemental", "warlock", "monk", "golem"],
            },
            {
                "level": 5,
                "zone": "Halls",
                "bar_threshold": 12000,
                "pip_count": 10,
                "monsters": ["eye", "scorpio", "succubus"],
            },
        ],
    },
    "earnings_config": {
        "active_month": "",
        "auto_rollover": True,
        "goal_cents": 10000,
        "pricing": {
            "youtube_membership_cents": 500,
            "twitch_sub_tier1_cents": 500,
            "twitch_sub_tier2_cents": 1000,
            "twitch_sub_tier3_cents": 2500,
            "twitch_sub_prime_cents": 500,
        },
        "tiktok_cents_per_coin": 0.5,
    },
}

DEFAULT_PROMO_GLOBAL: dict[str, Any] = {
    "double_points_until_ts": 0,
    "spend_enabled": True,
    "default_free_minutes": 5,
}

DEFAULT_BESTIARY_STATE: dict[str, Any] = {
    "level": 1,
    "bar_xp": 0,
    "sprint_xp": {},
    "heat_events": [],
    "hall_of_fame": [],
    "sprint_winners": [],
    "last_level_up_ts": 0,
    "session_summon_counts": {},
    "last_monster_by_user": {},
    "shatter_claimed_pips": [],
    "last_shatter_seq": 0,
    "last_shatter_ts": 0,
    "bar_contrib": {},
    "last_crown_reason": "",
    "last_crown_donor": 0,
}

DEFAULT_COMPANION_SETTINGS: dict[str, Any] = {
    "ui": {},
    "ui_vertical": {},
    "audio": {
        "output_device": "Default",
        "volume": 1.0,
        "mute": False,
        "shatter_sfx_enabled": True,
    },
}

DEFAULT_OBS_INV_LAYOUT: dict[str, Any] = {
    "enabled": False,
    "source_group": "INGAME - INV",
    "filter_crop": "Crop/Pad",
    "source_hud": "INGAME - INV",
    "filter_mask": "Image Mask/Blend",
    "crop_top_closed": 683,
    "crop_top_min": 380,
    "crop_top_boost": 0,
    "game_top_at_crop_min": 70,
    "game_top_at_crop_closed": 215,
    "full_expand_top_max": 100,
    "full_expand_height_min": 130,
    "short_box_height_max": 85,
    "short_box_crop_add": 250,
    "no_expand_max_height": 100,
    "margin_px": 12,
    "ui_to_obs_scale": 1.0,
    "pin_bottom": True,
    "scene_name": "",
    "follow_sources": [],
}

DEFAULT_OBS_UI_MENU_SCENES: tuple[str, ...] = (
    "interlevel",
    "title",
    "start",
    "hero_select",
    "rankings",
    "play_along_lobby",
)

DEFAULT_OBS_UI_ACTIONS: dict[str, Any] = {
    "enabled": False,
    "actions": [
        {
            "enabled": True,
            "scene_name": "V01 LIVE - MAIN",
            "source_name": "INGAME - TITLE",
            "scene_item_id": None,
            "when": {
                "scenes": list(DEFAULT_OBS_UI_MENU_SCENES),
                "windows": [],
            },
            "then": {"visible": True},
        },
        *[
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": src,
                "scene_item_id": None,
                "when": {
                    "scenes": ["alchemy", *DEFAULT_OBS_UI_MENU_SCENES],
                    "windows": [],
                },
                "then": {"visible": False},
            }
            for src in (
                "INGAME - GAME",
                "INGAME - INV",
                "INGAME - LOG",
                "INGAME - CHAL",
                "INGAME - STATUS",
            )
        ],
        {
            "enabled": True,
            "scene_name": "V01 LIVE - MAIN",
            "source_name": "INGAME - ALCHEMY",
            "scene_item_id": None,
            "when": {
                "scenes": ["alchemy"],
                "windows": [],
            },
            "then": {"visible": True},
        },
    ],
}

OBS_UI_MIGRATION_KEY = "obs_ui_migrations"
PLAY_ALONG_LOBBY_MIGRATION_ID = "play_along_lobby_v1"
_MENU_RULE_ANCHOR_SCENES = frozenset({"title", "rankings"})


def augment_ui_actions_with_play_along_lobby(
    config: dict[str, Any],
) -> tuple[dict[str, Any], bool]:
    """Augment existing menu-layout ui_actions rules to also match 'play_along_lobby'.

    Any action whose ``when.scenes`` targets ``title`` or ``rankings`` gets
    ``play_along_lobby`` appended if not already present (case-insensitive).
    Other rules (e.g. ``alchemy``-only, gameplay-only, or empty-scene filter rules)
    and all custom fields are preserved untouched.
    """
    if not isinstance(config, dict):
        return {}, False
    updated = copy.deepcopy(config)
    actions = updated.get("actions")
    if not isinstance(actions, list):
        return updated, False

    changed = False
    for action in actions:
        if not isinstance(action, dict):
            continue
        when = action.get("when")
        if not isinstance(when, dict):
            continue
        scenes = when.get("scenes")
        if not isinstance(scenes, list):
            continue
        normalized = {str(s).strip().lower() for s in scenes if str(s).strip()}
        if not (normalized & _MENU_RULE_ANCHOR_SCENES):
            continue
        if "play_along_lobby" in normalized or "playalonglobby" in normalized:
            continue
        scenes.append("play_along_lobby")
        changed = True
    return updated, changed

DEFAULT_COUNTERS: dict[str, Any] = {
    "total_fard": 0,
    "nine_challenge_deaths": 0,
    "streamer_chat_score": {
        "streamer": 0,
        "chat": 0,
        "streamer_label": "Streamer",
        "chat_label": "Chat",
    },
    "hero_name_state": {
        "current": "",
        "poll_active": False,
        "poll": None,
        "pot": {},
        "winners": [],
        "blocklist": [],
    },
    "session_state": {
        "fard_used": {},
        "first_words": {},
        "summon_last": {},
        "members": {},
        "stream_started_at": 0,
        "stream_offline_at": None,
        "hero_name_goo_polled": False,
        "hero_name_goo_polled_seed": None,
        "death_cost_deaths": 0,
        "play_along_claims": {},
    },
}

AUDIT_LOG_MAX_ROWS = 2000


def _now_ts() -> int:
    return int(time.time())


def _current_month_key() -> str:
    return datetime.datetime.now().strftime("%Y-%m")


def _seed_defaults_sync(conn: sqlite3.Connection) -> None:
    now = _now_ts()
    # 1. economy_config defaults
    for key, value in DEFAULT_ECONOMY_CONFIG.items():
        val = copy.deepcopy(value)
        if key == "earnings_config" and not val.get("active_month"):
            val["active_month"] = _current_month_key()
        conn.execute(
            "INSERT OR IGNORE INTO economy_config (key, value_json, updated_ts) VALUES (?, ?, ?)",
            (key, json.dumps(val), now),
        )

    # 2. active_promos global settings
    conn.execute(
        "INSERT OR IGNORE INTO active_promos (cost_key, free_until_ts, meta_json, updated_ts) VALUES (?, ?, ?, ?)",
        ("_global_settings", 0, json.dumps(DEFAULT_PROMO_GLOBAL), now),
    )

    # 3. bestiary_state defaults
    conn.execute(
        "INSERT OR IGNORE INTO bestiary_state (key, value_json, updated_ts) VALUES (?, ?, ?)",
        ("current", json.dumps(DEFAULT_BESTIARY_STATE), now),
    )
    conn.execute(
        "INSERT OR IGNORE INTO bestiary_state (key, value_json, updated_ts) VALUES (?, ?, ?)",
        ("summon_events", "[]", now),
    )

    # 4. companion_profiles default
    cur = conn.execute("SELECT COUNT(*) FROM companion_profiles")
    count = cur.fetchone()[0]
    if count == 0:
        conn.execute(
            "INSERT INTO companion_profiles (profile_name, is_active, revision, settings_json, updated_ts) VALUES (?, ?, ?, ?, ?)",
            ("default", 1, 1, json.dumps(DEFAULT_COMPANION_SETTINGS), now),
        )

    # 5. obs_ui_rules defaults
    conn.execute(
        "INSERT OR IGNORE INTO obs_ui_rules (rule_key, config_json, updated_ts) VALUES (?, ?, ?)",
        ("inv_layout", json.dumps(DEFAULT_OBS_INV_LAYOUT), now),
    )
    conn.execute(
        "INSERT OR IGNORE INTO obs_ui_rules (rule_key, config_json, updated_ts) VALUES (?, ?, ?)",
        ("ui_actions", json.dumps(DEFAULT_OBS_UI_ACTIONS), now),
    )

    # 6. counters_state defaults
    for key, value in DEFAULT_COUNTERS.items():
        conn.execute(
            "INSERT OR IGNORE INTO counters_state (key, value_json, updated_ts) VALUES (?, ?, ?)",
            (key, json.dumps(value), now),
        )

    # 7. One-time safe migrations for existing saved OBS UI rules
    _run_obs_ui_migrations_sync(conn, now)


def _run_obs_ui_migrations_sync(conn: sqlite3.Connection, now: int) -> None:
    """Apply idempotent one-time migrations to obs_ui_rules without clobbering user edits."""
    cur = conn.execute(
        "SELECT value_json FROM counters_state WHERE key = ?",
        (OBS_UI_MIGRATION_KEY,),
    )
    row = cur.fetchone()
    applied: list[str] = []
    if row is not None:
        try:
            parsed = json.loads(row[0])
            if isinstance(parsed, list):
                applied = [str(item) for item in parsed]
        except json.JSONDecodeError:
            applied = []

    if PLAY_ALONG_LOBBY_MIGRATION_ID not in applied:
        rule_row = conn.execute(
            "SELECT config_json FROM obs_ui_rules WHERE rule_key = 'ui_actions'"
        ).fetchone()
        if rule_row is not None:
            try:
                cfg = json.loads(rule_row[0])
            except json.JSONDecodeError:
                cfg = None
            if isinstance(cfg, dict):
                augmented, changed = augment_ui_actions_with_play_along_lobby(cfg)
                if changed:
                    conn.execute(
                        "UPDATE obs_ui_rules SET config_json = ?, updated_ts = ? WHERE rule_key = 'ui_actions'",
                        (json.dumps(augmented), now),
                    )
        applied.append(PLAY_ALONG_LOBBY_MIGRATION_ID)
        conn.execute(
            """
            INSERT INTO counters_state (key, value_json, updated_ts)
            VALUES (?, ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json = excluded.value_json,
                updated_ts = excluded.updated_ts
            """,
            (OBS_UI_MIGRATION_KEY, json.dumps(applied), now),
        )


def init_db_sync(db_path: Path | str) -> Path:
    """Synchronously create and seed the 9-table Hub SQLite database.

    Intended for CLI tools such as scripts/migrate_v1.py as well as synchronous setup.
    Returns the resolved Path to the database file.
    """
    resolved = Path(db_path).resolve()
    resolved.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(resolved))
    try:
        conn.executescript(SCHEMA_SQL)
        _seed_defaults_sync(conn)
        conn.commit()
    finally:
        conn.close()
    return resolved


class HubDatabase:
    """Async SQLite repository backing all Stream Hub 2.0 services."""

    def __init__(self, db_path: Path | str):
        self.db_path = Path(db_path).resolve()
        self._conn: Optional[aiosqlite.Connection] = None

    async def connect(self) -> None:
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        init_db_sync(self.db_path)
        self._conn = await aiosqlite.connect(str(self.db_path))
        self._conn.row_factory = aiosqlite.Row
        await self._conn.execute("PRAGMA journal_mode = WAL;")
        await self._conn.execute("PRAGMA foreign_keys = ON;")
        await self._conn.execute("PRAGMA busy_timeout = 5000;")
        await self._conn.commit()

    async def close(self) -> None:
        if self._conn is not None:
            await self._conn.close()
            self._conn = None

    @property
    def conn(self) -> aiosqlite.Connection:
        if self._conn is None:
            raise RuntimeError("HubDatabase is not connected; call await db.connect() first.")
        return self._conn

    # ------------------------------------------------------------------
    # Viewers
    # ------------------------------------------------------------------

    async def get_viewer(self, platform: str, username: str) -> Optional[dict[str, Any]]:
        plat = (platform or "twitch").strip().lower()
        ulow = (username or "").strip().lower().lstrip("@")
        if not ulow:
            return None
        cur = await self.conn.execute(
            "SELECT * FROM viewers WHERE platform = ? AND username_lower = ?",
            (plat, ulow),
        )
        row = await cur.fetchone()
        if row is not None:
            return dict(row)
        # Check legacy migrated 'global' record and adopt it seamlessly into the active platform
        if plat != "global":
            cur = await self.conn.execute(
                "SELECT * FROM viewers WHERE platform = 'global' AND username_lower = ?",
                (ulow,),
            )
            grow = await cur.fetchone()
            if grow is not None:
                d = dict(grow)
                await self.conn.execute(
                    """
                    INSERT INTO viewers (
                        platform, username_lower, username, chat_points, donor_points,
                        last_activity_ts, total_summons, sprint_xp, heat_xp, role
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        plat,
                        ulow,
                        username.strip().lstrip("@") or d["username"],
                        d["chat_points"],
                        d["donor_points"],
                        d["last_activity_ts"],
                        d["total_summons"],
                        d["sprint_xp"],
                        d["heat_xp"],
                        d["role"],
                    ),
                )
                await self.conn.execute(
                    "DELETE FROM viewers WHERE platform = 'global' AND username_lower = ?",
                    (ulow,),
                )
                await self.conn.commit()
                d["platform"] = plat
                d["username"] = username.strip().lstrip("@") or d["username"]
                return d
        return None

    async def get_or_create_viewer(self, platform: str, username: str) -> dict[str, Any]:
        plat = (platform or "twitch").strip().lower()
        clean_name = (username or "").strip().lstrip("@")
        ulow = clean_name.lower()
        existing = await self.get_viewer(plat, ulow)
        if existing is not None:
            if clean_name and existing["username"] != clean_name:
                await self.conn.execute(
                    "UPDATE viewers SET username = ? WHERE platform = ? AND username_lower = ?",
                    (clean_name, plat, ulow),
                )
                await self.conn.commit()
                existing["username"] = clean_name
            return existing
        await self.conn.execute(
            """
            INSERT INTO viewers (
                platform, username_lower, username, chat_points, donor_points,
                last_activity_ts, total_summons, sprint_xp, heat_xp, role
            ) VALUES (?, ?, ?, 0, 0, 0, 0, 0, 0, '')
            """,
            (plat, ulow, clean_name or ulow),
        )
        await self.conn.commit()
        return {
            "platform": plat,
            "username_lower": ulow,
            "username": clean_name or ulow,
            "chat_points": 0,
            "donor_points": 0,
            "last_activity_ts": 0,
            "total_summons": 0,
            "sprint_xp": 0,
            "heat_xp": 0,
            "role": "",
        }

    async def upsert_viewer(self, viewer: dict[str, Any]) -> None:
        plat = str(viewer["platform"]).strip().lower()
        ulow = str(viewer["username_lower"]).strip().lower()
        await self.conn.execute(
            """
            INSERT INTO viewers (
                platform, username_lower, username, chat_points, donor_points,
                last_activity_ts, total_summons, sprint_xp, heat_xp, role
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(platform, username_lower) DO UPDATE SET
                username = excluded.username,
                chat_points = excluded.chat_points,
                donor_points = excluded.donor_points,
                last_activity_ts = excluded.last_activity_ts,
                total_summons = excluded.total_summons,
                sprint_xp = excluded.sprint_xp,
                heat_xp = excluded.heat_xp,
                role = excluded.role
            """,
            (
                plat,
                ulow,
                str(viewer.get("username") or ulow),
                max(0, int(viewer.get("chat_points", 0))),
                max(0, int(viewer.get("donor_points", 0))),
                max(0, int(viewer.get("last_activity_ts", 0))),
                max(0, int(viewer.get("total_summons", 0))),
                max(0, int(viewer.get("sprint_xp", 0))),
                max(0, int(viewer.get("heat_xp", 0))),
                str(viewer.get("role") or ""),
            ),
        )
        await self.conn.commit()

    async def find_viewer_any_platform(self, username: str) -> Optional[dict[str, Any]]:
        ulow = (username or "").strip().lower().lstrip("@")
        if not ulow:
            return None
        cur = await self.conn.execute(
            """
            SELECT * FROM viewers
            WHERE username_lower = ?
            ORDER BY (donor_points + chat_points) DESC, last_activity_ts DESC
            LIMIT 1
            """,
            (ulow,),
        )
        row = await cur.fetchone()
        return dict(row) if row is not None else None

    async def list_viewers(
        self,
        *,
        search: str = "",
        platform: str = "",
        limit: int = 200,
        offset: int = 0,
    ) -> list[dict[str, Any]]:
        clauses = []
        params: list[Any] = []
        if search:
            clauses.append("username_lower LIKE ?")
            params.append(f"%{search.strip().lower()}%")
        if platform:
            clauses.append("platform = ?")
            params.append(platform.strip().lower())
        where = f"WHERE {' AND '.join(clauses)}" if clauses else ""
        sql = f"""
            SELECT * FROM viewers
            {where}
            ORDER BY (chat_points + donor_points) DESC, username_lower ASC
            LIMIT ? OFFSET ?
        """
        params.extend([max(1, min(1000, int(limit))), max(0, int(offset))])
        cur = await self.conn.execute(sql, params)
        rows = await cur.fetchall()
        return [dict(r) for r in rows]

    async def top_donor_viewers(self, limit: int = 3) -> list[dict[str, Any]]:
        cur = await self.conn.execute(
            """
            SELECT username, username_lower, platform, donor_points, chat_points
            FROM viewers
            WHERE donor_points > 0
            ORDER BY donor_points DESC, username_lower ASC
            LIMIT ?
            """,
            (max(1, int(limit)),),
        )
        return [dict(r) for r in await cur.fetchall()]

    async def all_viewers(self) -> list[dict[str, Any]]:
        cur = await self.conn.execute("SELECT * FROM viewers")
        return [dict(r) for r in await cur.fetchall()]

    async def delete_viewer(self, platform: str, username: str) -> bool:
        cur = await self.conn.execute(
            "DELETE FROM viewers WHERE platform = ? AND username_lower = ?",
            (platform.strip().lower(), username.strip().lower()),
        )
        await self.conn.commit()
        return cur.rowcount > 0

    async def replace_all_viewers(self, viewers: list[dict[str, Any]]) -> int:
        await self.conn.execute("DELETE FROM viewers")
        inserted = 0
        for viewer in viewers:
            plat = str(viewer.get("platform") or "twitch").strip().lower()
            raw_u = str(viewer.get("username") or viewer.get("username_lower") or "").strip().lstrip("@")
            ulow = str(viewer.get("username_lower") or raw_u).strip().lower().lstrip("@")
            if not ulow:
                continue
            await self.conn.execute(
                """
                INSERT INTO viewers (
                    platform, username_lower, username, chat_points, donor_points,
                    last_activity_ts, total_summons, sprint_xp, heat_xp, role
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(platform, username_lower) DO UPDATE SET
                    username = excluded.username,
                    chat_points = excluded.chat_points,
                    donor_points = excluded.donor_points,
                    last_activity_ts = excluded.last_activity_ts,
                    total_summons = excluded.total_summons,
                    sprint_xp = excluded.sprint_xp,
                    heat_xp = excluded.heat_xp,
                    role = excluded.role
                """,
                (
                    plat,
                    ulow,
                    raw_u or ulow,
                    max(0, int(viewer.get("chat_points", 0) or 0)),
                    max(0, int(viewer.get("donor_points", 0) or 0)),
                    max(0, int(viewer.get("last_activity_ts", 0) or 0)),
                    max(0, int(viewer.get("total_summons", 0) or 0)),
                    max(0, int(viewer.get("sprint_xp", 0) or 0)),
                    max(0, int(viewer.get("heat_xp", 0) or 0)),
                    str(viewer.get("role") or ""),
                ),
            )
            inserted += 1
        await self.conn.commit()
        return inserted

    async def clear_all_chat_points(self) -> int:
        cur = await self.conn.execute("UPDATE viewers SET chat_points = 0 WHERE chat_points != 0")
        await self.conn.commit()
        return int(cur.rowcount or 0)

    async def clear_all_donor_points(self) -> int:
        cur = await self.conn.execute("UPDATE viewers SET donor_points = 0 WHERE donor_points != 0")
        await self.conn.commit()
        return int(cur.rowcount or 0)

    async def prune_viewers(
        self,
        *,
        inactive_days: int,
        donor_below: int,
        max_chat_only: Optional[int] = None,
        now_ts: Optional[int] = None,
    ) -> int:
        now = int(now_ts if now_ts is not None else _now_ts())
        days = max(0, int(inactive_days))
        clauses = ["donor_points < ?"]
        params: list[Any] = [max(0, int(donor_below))]
        if days > 0:
            cutoff = now - days * 86400
            clauses.append("last_activity_ts < ?")
            params.append(cutoff)
        if max_chat_only is not None:
            clauses.append("chat_points <= ?")
            params.append(max(0, int(max_chat_only)))
        sql = f"DELETE FROM viewers WHERE {' AND '.join(clauses)}"
        cur = await self.conn.execute(sql, params)
        await self.conn.commit()
        return int(cur.rowcount or 0)

    async def save_viewer_undo_snapshot(self, label: str) -> dict[str, Any]:
        rows = await self.all_viewers()
        now = _now_ts()
        snapshot = {
            "ts": now,
            "label": str(label or "bulk change"),
            "count": len(rows),
            "viewers": rows,
        }
        await self.set_counter("viewer_undo_snapshot", snapshot)
        return {
            "available": True,
            "ts": now,
            "label": snapshot["label"],
            "count": snapshot["count"],
        }

    async def get_viewer_undo_meta(self) -> dict[str, Any]:
        raw = await self.get_counter("viewer_undo_snapshot")
        if isinstance(raw, dict) and isinstance(raw.get("viewers"), list):
            return {
                "available": True,
                "ts": int(raw.get("ts", 0) or 0),
                "label": str(raw.get("label") or ""),
                "count": int(raw.get("count", len(raw["viewers"])) or 0),
            }
        return {"available": False, "ts": 0, "label": "", "count": 0}

    async def restore_viewer_undo_snapshot(self) -> tuple[bool, int, str]:
        raw = await self.get_counter("viewer_undo_snapshot")
        if not isinstance(raw, dict) or not isinstance(raw.get("viewers"), list):
            return False, 0, ""
        label = str(raw.get("label") or "")
        restored = await self.replace_all_viewers(raw["viewers"])
        await self.set_counter("viewer_undo_snapshot", None)
        return True, restored, label

    # ------------------------------------------------------------------
    # Economy Config
    # ------------------------------------------------------------------

    async def get_economy_config(self) -> dict[str, Any]:
        cur = await self.conn.execute("SELECT key, value_json FROM economy_config")
        rows = await cur.fetchall()
        cfg = copy.deepcopy(DEFAULT_ECONOMY_CONFIG)
        for r in rows:
            try:
                cfg[r["key"]] = json.loads(r["value_json"])
            except json.JSONDecodeError:
                pass
        return cfg

    async def get_economy_value(self, key: str, default: Any = None) -> Any:
        cur = await self.conn.execute("SELECT value_json FROM economy_config WHERE key = ?", (key,))
        row = await cur.fetchone()
        if row is None:
            return copy.deepcopy(DEFAULT_ECONOMY_CONFIG.get(key, default))
        try:
            return json.loads(row["value_json"])
        except json.JSONDecodeError:
            return default

    async def set_economy_value(self, key: str, value: Any) -> None:
        now = _now_ts()
        await self.conn.execute(
            """
            INSERT INTO economy_config (key, value_json, updated_ts)
            VALUES (?, ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json = excluded.value_json,
                updated_ts = excluded.updated_ts
            """,
            (key, json.dumps(value), now),
        )
        await self.conn.commit()

    async def update_economy_config(self, updates: dict[str, Any]) -> dict[str, Any]:
        now = _now_ts()
        for k, v in updates.items():
            await self.conn.execute(
                """
                INSERT INTO economy_config (key, value_json, updated_ts)
                VALUES (?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET
                    value_json = excluded.value_json,
                    updated_ts = excluded.updated_ts
                """,
                (str(k), json.dumps(v), now),
            )
        await self.conn.commit()
        return await self.get_economy_config()

    # ------------------------------------------------------------------
    # Active Promos
    # ------------------------------------------------------------------

    async def get_promo_globals(self) -> dict[str, Any]:
        cur = await self.conn.execute(
            "SELECT meta_json FROM active_promos WHERE cost_key = '_global_settings'"
        )
        row = await cur.fetchone()
        base = dict(DEFAULT_PROMO_GLOBAL)
        if row is not None:
            try:
                parsed = json.loads(row["meta_json"])
                if isinstance(parsed, dict):
                    base.update(parsed)
            except json.JSONDecodeError:
                pass
        return base

    async def set_promo_globals(self, data: dict[str, Any]) -> dict[str, Any]:
        merged = await self.get_promo_globals()
        merged.update(data)
        now = _now_ts()
        await self.conn.execute(
            """
            INSERT INTO active_promos (cost_key, free_until_ts, meta_json, updated_ts)
            VALUES ('_global_settings', 0, ?, ?)
            ON CONFLICT(cost_key) DO UPDATE SET
                meta_json = excluded.meta_json,
                updated_ts = excluded.updated_ts
            """,
            (json.dumps(merged), now),
        )
        await self.conn.commit()
        return merged

    async def get_free_promos(self) -> dict[str, int]:
        cur = await self.conn.execute(
            "SELECT cost_key, free_until_ts FROM active_promos WHERE cost_key NOT LIKE '\\_%' ESCAPE '\\'"
        )
        rows = await cur.fetchall()
        return {r["cost_key"]: int(r["free_until_ts"]) for r in rows}

    async def set_free_promo(self, cost_key: str, free_until_ts: int, meta: Optional[dict[str, Any]] = None) -> None:
        now = _now_ts()
        await self.conn.execute(
            """
            INSERT INTO active_promos (cost_key, free_until_ts, meta_json, updated_ts)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(cost_key) DO UPDATE SET
                free_until_ts = excluded.free_until_ts,
                meta_json = excluded.meta_json,
                updated_ts = excluded.updated_ts
            """,
            (cost_key, int(free_until_ts), json.dumps(meta or {}), now),
        )
        await self.conn.commit()

    async def delete_free_promo(self, cost_key: str) -> None:
        await self.conn.execute("DELETE FROM active_promos WHERE cost_key = ?", (cost_key,))
        await self.conn.commit()

    async def clear_all_free_promos(self) -> None:
        await self.conn.execute(
            "DELETE FROM active_promos WHERE cost_key NOT LIKE '\\_%' ESCAPE '\\'"
        )
        await self.conn.commit()

    # ------------------------------------------------------------------
    # Earnings Events
    # ------------------------------------------------------------------

    async def insert_earnings_event(
        self,
        *,
        month_key: str,
        platform: str,
        kind: str,
        donor_name: str,
        amount_cents: int,
        meta: Optional[dict[str, Any]] = None,
        event_id: Optional[str] = None,
        created_ts: Optional[int] = None,
    ) -> tuple[bool, Optional[int]]:
        """Insert an earnings event; returns (inserted, row_id). Duplicate event_id returns (False, None)."""
        ts = int(created_ts if created_ts is not None else _now_ts())
        ev_id = (event_id or "").strip() or None
        try:
            cur = await self.conn.execute(
                """
                INSERT INTO earnings_events (
                    event_id, month_key, platform, kind, donor_name, amount_cents, meta_json, created_ts
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    ev_id,
                    month_key,
                    platform.strip().lower(),
                    kind.strip().lower(),
                    donor_name.strip(),
                    int(amount_cents),
                    json.dumps(meta or {}),
                    ts,
                ),
            )
            await self.conn.commit()
            return True, cur.lastrowid
        except sqlite3.IntegrityError:
            return False, None

    async def list_earnings_events(self, month_key: str) -> list[dict[str, Any]]:
        cur = await self.conn.execute(
            "SELECT * FROM earnings_events WHERE month_key = ? ORDER BY created_ts ASC, id ASC",
            (month_key,),
        )
        out = []
        for r in await cur.fetchall():
            d = dict(r)
            try:
                d["meta"] = json.loads(d.pop("meta_json", "{}"))
            except json.JSONDecodeError:
                d["meta"] = {}
            out.append(d)
        return out

    async def delete_earnings_event(self, row_id: int) -> Optional[dict[str, Any]]:
        cur = await self.conn.execute(
            "SELECT * FROM earnings_events WHERE id = ?",
            (int(row_id),),
        )
        row = await cur.fetchone()
        if row is None:
            return None
        d = dict(row)
        try:
            d["meta"] = json.loads(d.pop("meta_json", "{}"))
        except json.JSONDecodeError:
            d["meta"] = {}
        await self.conn.execute("DELETE FROM earnings_events WHERE id = ?", (int(row_id),))
        await self.conn.commit()
        return d

    async def delete_earnings_by_kind(self, month_key: str, kind: str) -> int:
        cur = await self.conn.execute(
            "DELETE FROM earnings_events WHERE month_key = ? AND kind = ?",
            (month_key, kind.strip().lower()),
        )
        await self.conn.commit()
        return cur.rowcount

    async def delete_earnings_month(self, month_key: str) -> int:
        cur = await self.conn.execute("DELETE FROM earnings_events WHERE month_key = ?", (month_key,))
        await self.conn.commit()
        return cur.rowcount

    # ------------------------------------------------------------------
    # Bestiary State
    # ------------------------------------------------------------------

    async def get_bestiary_value(self, key: str, default: Any = None) -> Any:
        cur = await self.conn.execute("SELECT value_json FROM bestiary_state WHERE key = ?", (key,))
        row = await cur.fetchone()
        if row is None:
            return copy.deepcopy(default)
        try:
            return json.loads(row["value_json"])
        except json.JSONDecodeError:
            return copy.deepcopy(default)

    async def set_bestiary_value(self, key: str, value: Any) -> None:
        now = _now_ts()
        await self.conn.execute(
            """
            INSERT INTO bestiary_state (key, value_json, updated_ts)
            VALUES (?, ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json = excluded.value_json,
                updated_ts = excluded.updated_ts
            """,
            (key, json.dumps(value), now),
        )
        await self.conn.commit()

    # ------------------------------------------------------------------
    # Companion Profiles
    # ------------------------------------------------------------------

    async def list_profiles(self) -> list[dict[str, Any]]:
        cur = await self.conn.execute(
            "SELECT profile_name, is_active, revision, settings_json, updated_ts FROM companion_profiles ORDER BY profile_name ASC"
        )
        out = []
        for r in await cur.fetchall():
            d = dict(r)
            d["is_active"] = bool(d["is_active"])
            try:
                d["settings"] = json.loads(d.pop("settings_json", "{}"))
            except json.JSONDecodeError:
                d["settings"] = copy.deepcopy(DEFAULT_COMPANION_SETTINGS)
            out.append(d)
        return out

    async def get_active_profile(self) -> dict[str, Any]:
        cur = await self.conn.execute(
            "SELECT profile_name, is_active, revision, settings_json, updated_ts FROM companion_profiles WHERE is_active = 1 LIMIT 1"
        )
        row = await cur.fetchone()
        if row is None:
            cur = await self.conn.execute(
                "SELECT profile_name, is_active, revision, settings_json, updated_ts FROM companion_profiles ORDER BY profile_name ASC LIMIT 1"
            )
            row = await cur.fetchone()
        if row is None:
            await self.save_profile("default", copy.deepcopy(DEFAULT_COMPANION_SETTINGS), activate=True)
            return await self.get_active_profile()
        d = dict(row)
        d["is_active"] = bool(d["is_active"])
        try:
            d["settings"] = json.loads(d.pop("settings_json", "{}"))
        except json.JSONDecodeError:
            d["settings"] = copy.deepcopy(DEFAULT_COMPANION_SETTINGS)
        return d

    async def get_profile(self, profile_name: str) -> Optional[dict[str, Any]]:
        cur = await self.conn.execute(
            "SELECT profile_name, is_active, revision, settings_json, updated_ts FROM companion_profiles WHERE profile_name = ?",
            (profile_name,),
        )
        row = await cur.fetchone()
        if row is None:
            return None
        d = dict(row)
        d["is_active"] = bool(d["is_active"])
        try:
            d["settings"] = json.loads(d.pop("settings_json", "{}"))
        except json.JSONDecodeError:
            d["settings"] = copy.deepcopy(DEFAULT_COMPANION_SETTINGS)
        return d

    async def save_profile(
        self,
        profile_name: str,
        settings: dict[str, Any],
        *,
        activate: bool = False,
    ) -> dict[str, Any]:
        name = profile_name.strip()
        if not name:
            raise ValueError("profile_name cannot be empty")
        now = _now_ts()
        existing = await self.get_profile(name)
        new_rev = (int(existing["revision"]) + 1) if existing else 1
        if activate:
            await self.conn.execute("UPDATE companion_profiles SET is_active = 0")
        is_active = 1 if (activate or (existing and existing["is_active"])) else 0
        await self.conn.execute(
            """
            INSERT INTO companion_profiles (profile_name, is_active, revision, settings_json, updated_ts)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(profile_name) DO UPDATE SET
                is_active = excluded.is_active,
                revision = excluded.revision,
                settings_json = excluded.settings_json,
                updated_ts = excluded.updated_ts
            """,
            (name, is_active, new_rev, json.dumps(settings), now),
        )
        await self.conn.commit()
        return {
            "profile_name": name,
            "is_active": bool(is_active),
            "revision": new_rev,
            "settings": settings,
            "updated_ts": now,
        }

    async def select_profile(self, profile_name: str) -> Optional[dict[str, Any]]:
        existing = await self.get_profile(profile_name.strip())
        if existing is None:
            return None
        now = _now_ts()
        new_rev = int(existing["revision"]) + 1
        await self.conn.execute("UPDATE companion_profiles SET is_active = 0")
        await self.conn.execute(
            "UPDATE companion_profiles SET is_active = 1, revision = ?, updated_ts = ? WHERE profile_name = ?",
            (new_rev, now, existing["profile_name"]),
        )
        await self.conn.commit()
        existing["is_active"] = True
        existing["revision"] = new_rev
        existing["updated_ts"] = now
        return existing

    async def delete_profile(self, profile_name: str) -> bool:
        name = profile_name.strip()
        if name == "default":
            return False
        existing = await self.get_profile(name)
        if existing is None:
            return False
        await self.conn.execute("DELETE FROM companion_profiles WHERE profile_name = ?", (name,))
        if existing["is_active"]:
            await self.conn.execute("UPDATE companion_profiles SET is_active = 1 WHERE profile_name = 'default'")
        await self.conn.commit()
        return True

    # ------------------------------------------------------------------
    # OBS UI Rules
    # ------------------------------------------------------------------

    async def get_obs_rule(self, rule_key: str, default: Any = None) -> dict[str, Any]:
        cur = await self.conn.execute(
            "SELECT config_json FROM obs_ui_rules WHERE rule_key = ?", (rule_key,)
        )
        row = await cur.fetchone()
        if row is None:
            return copy.deepcopy(default if default is not None else {})
        try:
            data = json.loads(row["config_json"])
            return data if isinstance(data, dict) else copy.deepcopy(default or {})
        except json.JSONDecodeError:
            return copy.deepcopy(default if default is not None else {})

    async def set_obs_rule(self, rule_key: str, config: dict[str, Any]) -> dict[str, Any]:
        now = _now_ts()
        await self.conn.execute(
            """
            INSERT INTO obs_ui_rules (rule_key, config_json, updated_ts)
            VALUES (?, ?, ?)
            ON CONFLICT(rule_key) DO UPDATE SET
                config_json = excluded.config_json,
                updated_ts = excluded.updated_ts
            """,
            (rule_key, json.dumps(config), now),
        )
        await self.conn.commit()
        return config

    # ------------------------------------------------------------------
    # Counters State
    # ------------------------------------------------------------------

    async def get_counter(self, key: str, default: Any = None) -> Any:
        cur = await self.conn.execute("SELECT value_json FROM counters_state WHERE key = ?", (key,))
        row = await cur.fetchone()
        if row is None:
            return copy.deepcopy(DEFAULT_COUNTERS.get(key, default))
        try:
            return json.loads(row["value_json"])
        except json.JSONDecodeError:
            return copy.deepcopy(DEFAULT_COUNTERS.get(key, default))

    async def set_counter(self, key: str, value: Any) -> None:
        now = _now_ts()
        await self.conn.execute(
            """
            INSERT INTO counters_state (key, value_json, updated_ts)
            VALUES (?, ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json = excluded.value_json,
                updated_ts = excluded.updated_ts
            """,
            (key, json.dumps(value), now),
        )
        await self.conn.commit()

    # ------------------------------------------------------------------
    # Audit Log
    # ------------------------------------------------------------------

    async def append_audit(
        self,
        *,
        category: str,
        source: str = "",
        event_type: str = "",
        platform: str = "",
        username: str = "",
        summary: str = "",
        payload: Optional[dict[str, Any]] = None,
        ts: Optional[int] = None,
    ) -> int:
        now = int(ts if ts is not None else _now_ts())
        cur = await self.conn.execute(
            """
            INSERT INTO audit_log (ts, category, source, event_type, platform, username, summary, payload_json)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                now,
                category,
                source,
                event_type,
                platform,
                username,
                summary,
                json.dumps(payload or {}, default=str),
            ),
        )
        row_id = cur.lastrowid or 0
        # Keep ring buffer bounded
        if row_id % 100 == 0:
            await self.conn.execute(
                """
                DELETE FROM audit_log
                WHERE id NOT IN (
                    SELECT id FROM audit_log ORDER BY id DESC LIMIT ?
                )
                """,
                (AUDIT_LOG_MAX_ROWS,),
            )
        await self.conn.commit()
        return row_id

    async def list_audit(self, *, limit: int = 100, category: str = "") -> list[dict[str, Any]]:
        if category:
            cur = await self.conn.execute(
                "SELECT * FROM audit_log WHERE category = ? ORDER BY id DESC LIMIT ?",
                (category, max(1, min(500, int(limit)))),
            )
        else:
            cur = await self.conn.execute(
                "SELECT * FROM audit_log ORDER BY id DESC LIMIT ?",
                (max(1, min(500, int(limit))),),
            )
        out = []
        for r in await cur.fetchall():
            d = dict(r)
            try:
                d["payload"] = json.loads(d.pop("payload_json", "{}"))
            except json.JSONDecodeError:
                d["payload"] = {}
            out.append(d)
        return out

    async def get_audit_entry(self, audit_id: int) -> Optional[dict[str, Any]]:
        cur = await self.conn.execute("SELECT * FROM audit_log WHERE id = ?", (int(audit_id),))
        row = await cur.fetchone()
        if row is None:
            return None
        d = dict(row)
        try:
            d["payload"] = json.loads(d.pop("payload_json", "{}"))
        except json.JSONDecodeError:
            d["payload"] = {}
        return d

    async def update_audit_payload(self, audit_id: int, payload: dict[str, Any]) -> bool:
        cur = await self.conn.execute(
            "UPDATE audit_log SET payload_json = ? WHERE id = ?",
            (json.dumps(payload or {}, default=str), int(audit_id)),
        )
        await self.conn.commit()
        return (cur.rowcount or 0) > 0

    async def list_activity(
        self,
        *,
        kind: str = "all",
        search: str = "",
        limit: int = 100,
    ) -> list[dict[str, Any]]:
        k = (kind or "all").strip().lower()
        clauses: list[str] = []
        params: list[Any] = []
        if k in ("spend", "summon", "failed"):
            clauses.append("category = ?")
            params.append(k)
        else:
            clauses.append("category IN ('spend', 'summon', 'failed')")
        q = (search or "").strip().lower()
        if q:
            like = f"%{q}%"
            clauses.append(
                "(LOWER(username) LIKE ? OR LOWER(summary) LIKE ? OR LOWER(event_type) LIKE ? "
                "OR LOWER(platform) LIKE ? OR LOWER(payload_json) LIKE ?)"
            )
            params.extend([like, like, like, like, like])
        where = f"WHERE {' AND '.join(clauses)}"
        params.append(max(1, min(500, int(limit))))
        cur = await self.conn.execute(
            f"SELECT * FROM audit_log {where} ORDER BY id DESC LIMIT ?",
            params,
        )
        out = []
        for r in await cur.fetchall():
            d = dict(r)
            try:
                d["payload"] = json.loads(d.pop("payload_json", "{}"))
            except json.JSONDecodeError:
                d["payload"] = {}
            out.append(d)
        return out
