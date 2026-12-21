"""Tests for config loading, secrets parsing, and 9-table SQLite schema."""
from __future__ import annotations

import json
import sqlite3
from pathlib import Path

import pytest

from hub.app.config import load_settings, parse_env_file
from hub.app.db import (
    DEFAULT_OBS_UI_ACTIONS,
    OBS_UI_MIGRATION_KEY,
    PLAY_ALONG_LOBBY_MIGRATION_ID,
    HubDatabase,
    augment_ui_actions_with_play_along_lobby,
    init_db_sync,
)

EXPECTED_TABLES = [
    "active_promos",
    "audit_log",
    "bestiary_state",
    "companion_profiles",
    "counters_state",
    "earnings_events",
    "economy_config",
    "obs_ui_rules",
    "viewers",
]


def test_init_db_sync_creates_all_9_tables(tmp_path: Path):
    db_file = tmp_path / "hub.db"
    init_db_sync(db_file)
    conn = sqlite3.connect(str(db_file))
    try:
        tables = sorted(
            r[0]
            for r in conn.execute(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"
            ).fetchall()
        )
    finally:
        conn.close()
    assert tables == EXPECTED_TABLES


def test_secrets_env_and_tiktok_config(tmp_path: Path):
    env_file = tmp_path / "secrets.env"
    env_file.write_text(
        '# comment\n'
        'OBS_WS_PASSWORD="my-secret-pw"\n'
        'TIKTOK_USERNAME = @DaltonGoesFast \n'
        'EULERSTREAM_API_KEY="euler_test_key"\n',
        encoding="utf-8",
    )
    parsed = parse_env_file(env_file)
    assert parsed["OBS_WS_PASSWORD"] == "my-secret-pw"
    assert parsed["TIKTOK_USERNAME"] == "@DaltonGoesFast"
    assert parsed["EULERSTREAM_API_KEY"] == "euler_test_key"

    settings = load_settings(data_dir=tmp_path, enable_outbound_bridges=False)
    assert settings.obs_ws_password == "my-secret-pw"
    assert settings.tiktok_username == "DaltonGoesFast"
    assert settings.eulerstream_api_key == "euler_test_key"
    assert settings.tiktok_poll_interval_sec == 30.0
    assert not hasattr(settings, "casterlabs_port")
    assert not hasattr(settings, "casterlabs_ws_url")


@pytest.mark.asyncio
async def test_legacy_global_viewer_adopted_seamlessly(tmp_path: Path):
    db = HubDatabase(tmp_path / "adopt.db")
    await db.connect()
    try:
        await db.upsert_viewer(
            {
                "platform": "global",
                "username_lower": "legacyhero",
                "username": "LegacyHero",
                "chat_points": 120,
                "donor_points": 450,
            }
        )
        adopted = await db.get_viewer("twitch", "LegacyHero")
        assert adopted is not None
        assert adopted["platform"] == "twitch"
        assert adopted["chat_points"] == 120
        assert adopted["donor_points"] == 450
        # Original global stub must be removed to prevent double-counting
        cur = await db.conn.execute(
            "SELECT COUNT(*) FROM viewers WHERE platform = 'global' AND username_lower = 'legacyhero'"
        )
        assert (await cur.fetchone())[0] == 0
    finally:
        await db.close()


def test_augment_ui_actions_with_play_along_lobby_preserves_custom_rules():
    existing = {
        "enabled": True,
        "custom_meta": "keep-me",
        "actions": [
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - TITLE",
                "when": {"scenes": ["interlevel", "title", "start", "hero_select", "rankings"], "windows": []},
                "then": {"visible": True},
            },
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - GAME",
                "when": {"scenes": ["alchemy", "title", "rankings"], "windows": []},
                "then": {"visible": False},
            },
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - ALCHEMY",
                "when": {"scenes": ["alchemy"], "windows": []},
                "then": {"visible": True},
            },
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - GAME",
                "when": {"scenes": [], "windows": []},
                "then": {"filters": [{"name": "Image Mask/Blend", "enabled": False}]},
            },
        ],
    }

    updated, changed = augment_ui_actions_with_play_along_lobby(existing)
    assert changed is True
    assert updated["custom_meta"] == "keep-me"
    assert "play_along_lobby" in updated["actions"][0]["when"]["scenes"]
    assert "play_along_lobby" in updated["actions"][1]["when"]["scenes"]
    assert updated["actions"][2]["when"]["scenes"] == ["alchemy"]
    assert updated["actions"][3]["when"]["scenes"] == []
    # Idempotent when run again
    updated2, changed2 = augment_ui_actions_with_play_along_lobby(updated)
    assert changed2 is False
    assert updated2 == updated


@pytest.mark.asyncio
async def test_existing_hub_db_obs_ui_rules_migrates_once_without_clobbering_edits(tmp_path: Path):
    db_file = tmp_path / "existing.db"
    init_db_sync(db_file)

    # Simulate an older hub.db created before play_along_lobby existed
    legacy_ui_actions = {
        "enabled": True,
        "actions": [
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - TITLE",
                "scene_item_id": None,
                "when": {"scenes": ["interlevel", "title", "start", "hero_select", "rankings"], "windows": []},
                "then": {"visible": True},
            },
            {
                "enabled": True,
                "scene_name": "V01 LIVE - MAIN",
                "source_name": "INGAME - ALCHEMY",
                "scene_item_id": None,
                "when": {"scenes": ["alchemy"], "windows": []},
                "then": {"visible": True},
            },
        ],
    }
    conn = sqlite3.connect(str(db_file))
    try:
        conn.execute(
            "UPDATE obs_ui_rules SET config_json = ? WHERE rule_key = 'ui_actions'",
            (json.dumps(legacy_ui_actions),),
        )
        conn.execute("DELETE FROM counters_state WHERE key = ?", (OBS_UI_MIGRATION_KEY,))
        conn.commit()
    finally:
        conn.close()

    # Connecting HubDatabase runs the one-time safe migration
    db = HubDatabase(db_file)
    await db.connect()
    try:
        migrated = await db.get_obs_rule("ui_actions", DEFAULT_OBS_UI_ACTIONS)
        assert migrated["enabled"] is True
        assert "play_along_lobby" in migrated["actions"][0]["when"]["scenes"]
        assert migrated["actions"][1]["when"]["scenes"] == ["alchemy"]
        assert PLAY_ALONG_LOBBY_MIGRATION_ID in (await db.get_counter(OBS_UI_MIGRATION_KEY, []))

        # obs_ui_rules table still has exactly 2 rows (inv_layout + ui_actions)
        cur = await db.conn.execute("SELECT COUNT(*) FROM obs_ui_rules")
        assert (await cur.fetchone())[0] == 2

        # User explicitly removes play_along_lobby and saves; next restart MUST NOT re-add it
        migrated["actions"][0]["when"]["scenes"].remove("play_along_lobby")
        await db.set_obs_rule("ui_actions", migrated)
    finally:
        await db.close()

    # Reconnect (simulating Hub restart)
    db2 = HubDatabase(db_file)
    await db2.connect()
    try:
        after_restart = await db2.get_obs_rule("ui_actions", DEFAULT_OBS_UI_ACTIONS)
        assert "play_along_lobby" not in after_restart["actions"][0]["when"]["scenes"]
    finally:
        await db2.close()
