"""Unit tests for scripts/migrate_v1.py (dry-run, SQLite import, assets, OBS sanitization, idempotency)."""

from __future__ import annotations

import asyncio
import json
import re
import sqlite3
import sys
from pathlib import Path
from typing import Any

import pytest

REPO_ROOT = Path(__file__).resolve().parents[2]
if str(REPO_ROOT) not in sys.path:
    sys.path.insert(0, str(REPO_ROOT))

from hub.app.db import HubDatabase
from scripts import migrate_v1


def _build_synthetic_fixture(tmp_path: Path) -> dict[str, Path]:
    """Create isolated synthetic v1 repo, OBS config dir, assets, sounds, and Godot userdata."""
    v1_root = tmp_path / "v1_repo"
    v1_ui = v1_root / "Lastest UI"
    v1_ui.mkdir(parents=True)

    # 1. viewer_points.txt (normal row, legacy pts < donor_pts row, helper role row)
    (v1_ui / "viewer_points.txt").write_text(
        "\n".join(
            [
                "alice|500|1796000001|200|helper",
                "legacybob|300|1796000002|346|",
                "charlie|150|1796000003|0|hurter",
                "malformed_line",
            ]
        )
        + "\n",
        encoding="utf-8",
    )

    # 2. points_config.json + bestiary_config.json
    (v1_ui / "points_config.json").write_text(
        json.dumps(
            {
                "cost_per_gold": 7,
                "points_per_message": 5,
                "chat_point_cap": 1000,
                "donor_points_per_cent": 10,
                "cost_per_monster": {"rat": 5, "crab": 15},
            }
        ),
        encoding="utf-8",
    )
    (v1_ui / "bestiary_config.json").write_text(
        json.dumps({"summon_exp_multiplier": 1.25, "heat_window_sec": 1200}),
        encoding="utf-8",
    )

    # 3. monthly_earnings.json (includes a month with exact events + a month needing reconciliation)
    (v1_ui / "monthly_earnings.json").write_text(
        json.dumps(
            {
                "active_month": "2026-12",
                "auto_rollover": True,
                "goal_cents": 20000,
                "pricing": {
                    "youtube_membership_cents": 500,
                    "twitch_sub_tier1_cents": 500,
                },
                "updated_at": 1796589000,
                "months": {
                    "2026-12": {
                        "total_cents": 1500,
                        "youtube_cents": 1000,
                        "twitch_cents": 500,
                        "events": [
                            {
                                "ts": 1796579000.5,
                                "platform": "youtube",
                                "kind": "superchat",
                                "username": "Alice",
                                "cents": 1000,
                                "currency": "USD",
                                "count": 1,
                            },
                            {
                                "ts": 1796580000.0,
                                "platform": "twitch",
                                "kind": "sub",
                                "username": "Charlie",
                                "cents": 500,
                                "currency": "USD",
                                "count": 1,
                                "tier": "1",
                            },
                        ],
                    },
                    "2026-11": {
                        "total_cents": 2500,
                        "youtube_cents": 2500,
                        "twitch_cents": 0,
                        "events": [
                            {
                                "ts": 1793000000,
                                "platform": "youtube",
                                "kind": "superchat",
                                "username": "Alice",
                                "cents": 1000,
                            }
                        ],
                    },
                },
            }
        ),
        encoding="utf-8",
    )

    # 4. bestiary_state.json + summon_session_counts.json
    (v1_ui / "bestiary_state.json").write_text(
        json.dumps(
            {
                "level": 2,
                "bar_xp": 850,
                "sprint_xp": {"alice": {"xp": 120, "display": "Alice"}},
                "heat_events": [],
                "hall_of_fame": [{"level": 1, "zone": "Sewers", "user": "Alice", "xp": 500}],
                "sprint_winners": [],
                "last_level_up_ts": 1796000100,
                "session_summon_counts": {"Alice": 10},
                "last_monster_by_user": {"alice": "crab"},
                "shatter_claimed_pips": [1, 2],
                "last_shatter_seq": 2,
                "last_shatter_ts": 1796000200,
                "bar_contrib": {"alice": 120},
            }
        ),
        encoding="utf-8",
    )
    (v1_ui / "summon_session_counts.json").write_text(
        json.dumps({"Alice": 14, "Charlie": 3}),
        encoding="utf-8",
    )

    # 5. Counters, hero name, promos, spend flag
    (v1_ui / "totalfard.txt").write_text("2021\n", encoding="utf-8")
    (v1_ui / "nine_challenge_deaths.json").write_text(json.dumps({"count": 1649}), encoding="utf-8")
    (v1_ui / "streamer_chat_score.json").write_text(
        json.dumps({"streamer": 12, "chat": 34, "streamer_label": "Streamer", "chat_label": "Chat"}),
        encoding="utf-8",
    )
    (v1_ui / "hero_name_blocklist.txt").write_text(
        "# comment\nbadword1\nBadWord2\n",
        encoding="utf-8",
    )
    (v1_ui / "hero_name_winner.txt").write_text("RatKing\n", encoding="utf-8")
    (v1_ui / "hero_name_pot.json").write_text(
        json.dumps({"alice": {"name": "RatKing", "username": "Alice", "ts": 1796000010}}),
        encoding="utf-8",
    )
    (v1_ui / "hero_name_winners.json").write_text(
        json.dumps({"usernames": ["alice"], "updated_at": 1796000020}),
        encoding="utf-8",
    )
    (v1_ui / "session_state.json").write_text(
        json.dumps({"fard_used": {"alice": True}, "first_words": {"alice": True}}),
        encoding="utf-8",
    )
    # UTF-8 BOM test on free_until.json
    (v1_ui / "free_until.json").write_text(
        json.dumps({"cost_per_monster.rat": 1999999999}),
        encoding="utf-8-sig",
    )
    (v1_ui / "spend_disabled.txt").write_text("1", encoding="utf-8")
    (v1_ui / "double_points_end.txt").write_text("1999999888", encoding="utf-8")
    (v1_ui / "streamdeck_free_duration.txt").write_text("7", encoding="utf-8")

    # 6. Companion settings + presets + Godot userdata with secrets that MUST be stripped
    (v1_ui / "companion_settings_remote.json").write_text(
        json.dumps(
            {
                "revision": 42,
                "updated_at": 1796000500.5,
                "source": "companion",
                "settings": {
                    "network": {
                        "bestiary_hud_enabled": True,
                        "obs_main_scene_name": "LIVE - MAIN",
                        "obs_ws_password": "SUPER_SECRET_OBS_PW",
                        "viewer_counts_twitch_client_secret": "SECRET_TWITCH",
                    },
                    "ui": {
                        "alert_hold_sec": 3.0,
                        "audio_volume": 0.85,
                        "audio_mute": False,
                        "shatter_sfx_enabled": True,
                    },
                    "ui_vertical": {"vertical_scale": 1.2},
                },
            }
        ),
        encoding="utf-8",
    )
    presets_dir = v1_ui / "companion_settings_presets"
    presets_dir.mkdir()
    (presets_dir / "mainWaudio.json").write_text(
        json.dumps(
            {
                "name": "mainWaudio",
                "settings": {
                    "network": {"bestiary_hud_enabled": True},
                    "ui": {"alert_hold_sec": 2.0, "audio_volume": 1.0},
                    "ui_vertical": {},
                },
            }
        ),
        encoding="utf-8",
    )

    godot_dir = tmp_path / "godot_userdata"
    godot_dir.mkdir()
    (godot_dir / "companion_settings.cfg").write_text(
        "\n".join(
            [
                "[network]",
                'obs_ws_password="DO_NOT_IMPORT"',
                'viewer_counts_youtube_api_key="AIzaFAKEKEY"',
                'viewer_counts_casterlabs_url="https://widgets.casterlabs.co/?authorization=SECRET"',
                "[ui]",
                'audio_output_device="Focusrite USB Audio"',
                "audio_volume=0.85",
                "audio_mute=false",
                "shatter_sfx_enabled=true",
            ]
        )
        + "\n",
        encoding="utf-8",
    )

    # 7. OBS UI rules
    (v1_ui / "obs_inv_layout.example.json").write_text(
        json.dumps(
            {
                "enabled": True,
                "obs_ws_url": "ws://127.0.0.1:4456",
                "source_group": "INGAME - INV",
                "crop_top_closed": 683,
            }
        ),
        encoding="utf-8",
    )
    (v1_ui / "obs_ui_actions.json").write_text(
        json.dumps(
            {
                "enabled": True,
                "obs_ws_url": "ws://127.0.0.1:4456",
                "actions": [{"scene_name": "V01 LIVE - MAIN", "source_name": "INGAME - TITLE"}],
            }
        ),
        encoding="utf-8",
    )

    # 8. External assets & sounds
    assets_src = tmp_path / "external_assets"
    assets_src.mkdir()
    (assets_src / "game maks.png").write_bytes(b"PNG_GAME_MASK")
    (assets_src / "mask inv 1.png").write_bytes(b"PNG_INV_MASK")
    (assets_src / "mrbeast.png").write_bytes(b"PNG_MRBEAST")
    (assets_src / "Screenshot 2026-09-07 16-47-37.png").write_bytes(b"PNG_SHOT1")
    music_src = assets_src / "music"
    music_src.mkdir()
    (music_src / "sewers_1.mp3").write_bytes(b"MP3_SEWERS_1")
    (music_src / "boss_1.mp3").write_bytes(b"MP3_BOSS_1")
    # Tool directory inside music should NOT be copied
    tool_dir = music_src / "XRECODE3_Win64"
    tool_dir.mkdir()
    (tool_dir / "tool.exe").write_bytes(b"EXE_IGNORED")

    sounds_src = tmp_path / "external_sounds"
    sounds_src.mkdir()
    for sname in migrate_v1.CANONICAL_SOUND_FILENAMES:
        (sounds_src / sname).write_bytes(f"MP3_{sname}".encode("utf-8"))

    # 9. OBS 32.2.2 synthetic config with real-style leaks to sanitize
    obs_dir = tmp_path / "obs_config"
    scenes_dir = obs_dir / "basic" / "scenes"
    profile_dir = obs_dir / "basic" / "profiles" / "SPD"
    ws_dir = obs_dir / "plugin_config" / "obs-websocket"
    scenes_dir.mkdir(parents=True)
    profile_dir.mkdir(parents=True)
    ws_dir.mkdir(parents=True)

    scene_payload = {
        "name": "New_for_32",
        "sources": [
            {
                "name": "INGAME - GAME",
                "id": "source-clone",
                "filters": [
                    {
                        "name": "Image Mask/Blend",
                        "settings": {
                            "image_path": "C:/Users/fakeuser/Pictures/!Stream Assets/game maks.png"
                        },
                    }
                ],
            },
            {
                "name": "INGAME - INV",
                "id": "source-clone",
                "filters": [
                    {
                        "name": "Image Mask/Blend",
                        "settings": {
                            "image_path": "C:/Users/fakeuser/Pictures/!Stream Assets/mask inv 1.png"
                        },
                    }
                ],
            },
            {
                "name": "CHAT",
                "id": "browser_source",
                "settings": {
                    "url": (
                        "https://widgets.casterlabs.co/caffeinated/loader.html"
                        "?pluginId=co.casterlabs.defaultwidgets"
                        "&widgetId=abc-123"
                        "&authorization=LIVE_SECRET_TOKEN_XYZ123"
                        "&port=8092&mode=WIDGET"
                    )
                },
            },
            {
                "name": "SPD OST",
                "id": "vlc_source",
                "settings": {
                    "playlist": [
                        {"value": "C:/Users/fakeuser/Documents/My Games/SPD assets/assets/music"}
                    ]
                },
            },
            {
                "name": "Image",
                "id": "image_source",
                "settings": {"file": "C:/Users/fakeuser/Pictures/mrbeast.png"},
            },
            {
                "name": "TEST SCENE",
                "id": "image_source",
                "settings": {
                    "file": "C:/Users/fakeuser/Videos/Screenshot 2026-09-07 16-47-37.png"
                },
            },
            {
                "name": "Facecam",
                "id": "dshow_input",
                "settings": {
                    "video_device_id": r"Elgato Facecam:\\?\usb#22vid_0fd9&pid_0078#22{65e8773d}\global"
                },
            },
        ],
        "modules": {
            "output-timer": {"streamTimerHours": 0},
            "advanced-scene-switcher": {
                "settingsLockPassword": "SWITCHER_SECRET_PASSWORD",
                "lastImportPath": "C:/Users/fakeuser/Desktop/macro.json",
            },
        },
    }
    (scenes_dir / "New_for_32.json").write_text(json.dumps(scene_payload, indent=2), encoding="utf-8")

    (profile_dir / "basic.ini").write_text(
        "\n".join(
            [
                "[SimpleOutput]",
                r"FilePath=C:\\Users\\fakeuser\\Videos",
                "VBitrate=6000",
                "[AdvOut]",
                r"RecFilePath=C:\\Users\\fakeuser\\Videos",
                r"FFFilePath=C:\\Users\\fakeuser\\Videos",
                "[Panels]",
                "CookieId=ABCD1234EFGH5678",
                "[Twitch]",
                "UUID=1234567890abcdef",
                "RefreshToken=FAKE_REFRESH_TOKEN",
                "Token=FAKE_OAUTH_TOKEN",
                "[Auth]",
                "Type=twitch",
                "[Video]",
                "BaseCX=1920",
                "BaseCY=1080",
            ]
        )
        + "\n",
        encoding="utf-8",
    )
    (profile_dir / "recordEncoder.json").write_text('{"rate_control":"CQP"}\n', encoding="utf-8")
    (profile_dir / "recordEncoder.json.bak").write_text('{"old":true}\n', encoding="utf-8")
    (profile_dir / "streamEncoder.json").write_text('{"keyint_sec":2}\n', encoding="utf-8")
    (profile_dir / "service.json").write_text(
        '{"settings":{"key":"live_STREAM_KEY_DO_NOT_COPY"}}\n', encoding="utf-8"
    )
    (profile_dir / "service.json.bak").write_text(
        '{"settings":{"key":"live_STREAM_KEY_BAK"}}\n', encoding="utf-8"
    )

    (ws_dir / "config.json").write_text(
        json.dumps(
            {
                "server_enabled": True,
                "server_port": 4455,
                "server_password": "REAL_OBS_WS_PASSWORD",
            }
        ),
        encoding="utf-8",
    )

    # 10. Destination 2.0 repo root with pre-existing ShatterEvent1.mp3
    dest_root = tmp_path / "dest_2_0"
    (dest_root / "companion" / "assets" / "sounds").mkdir(parents=True)
    (dest_root / "companion" / "assets" / "sounds" / "ShatterEvent1.mp3").write_bytes(b"ORIG_SHATTER")

    return {
        "v1_root": v1_root,
        "obs_dir": obs_dir,
        "assets_src": assets_src,
        "sounds_src": sounds_src,
        "godot_dir": godot_dir,
        "dest_root": dest_root,
    }


def test_dry_run_writes_nothing_and_passes_audit(tmp_path: Path) -> None:
    fx = _build_synthetic_fixture(tmp_path)
    report = migrate_v1.run_migration(
        v1_root=fx["v1_root"],
        obs_config_dir=fx["obs_dir"],
        dest_root=fx["dest_root"],
        asset_search_dirs=[fx["assets_src"]],
        sounds_sources=[fx["sounds_src"]],
        godot_userdata_dir=fx["godot_dir"],
        dry_run=True,
    )

    assert report.dry_run is True
    assert report.audit_passed is True
    assert report.audit_findings == []
    assert report.db_counts["viewers"] == 3
    assert report.db_counts["earnings_events"] == 4  # 2 in 2026-12 + 1 in 2026-11 + 1 reconcile
    assert report.db_counts["companion_profiles"] == 2
    assert report.db_counts["total_fard"] == 2021
    assert report.db_counts["nine_challenge_deaths"] == 1649
    assert report.db_counts["hero_name_blocklist"] == 2
    assert len(report.music_copied) == 2
    assert len(report.sounds_copied) == len(migrate_v1.CANONICAL_SOUND_FILENAMES)
    assert "basic/profiles/SPD/service.json" in report.obs_excluded_files

    # Verify ZERO files were written on disk
    assert not (fx["dest_root"] / "runtime" / "data" / "hub.db").exists()
    assert not (fx["dest_root"] / "stack" / "obs").exists()
    assert not (fx["dest_root"] / "stack" / "assets").exists()
    assert not (fx["dest_root"] / "companion" / "assets" / "sounds" / "fart-with-reverb.mp3").exists()


def test_full_migration_sqlite_hub_compatibility_and_obs_sanitization(tmp_path: Path) -> None:
    fx = _build_synthetic_fixture(tmp_path)
    report = migrate_v1.run_migration(
        v1_root=fx["v1_root"],
        obs_config_dir=fx["obs_dir"],
        dest_root=fx["dest_root"],
        asset_search_dirs=[fx["assets_src"]],
        sounds_sources=[fx["sounds_src"]],
        godot_userdata_dir=fx["godot_dir"],
        dry_run=False,
    )

    assert report.audit_passed is True
    assert report.audit_findings == []

    # 1. Verify assets & sounds copied (and pre-existing ShatterEvent1.mp3 intact)
    assets_dir = fx["dest_root"] / "stack" / "assets"
    assert (assets_dir / "game maks.png").read_bytes() == b"PNG_GAME_MASK"
    assert (assets_dir / "mask inv 1.png").read_bytes() == b"PNG_INV_MASK"
    assert (assets_dir / "mrbeast.png").read_bytes() == b"PNG_MRBEAST"
    assert (assets_dir / "Screenshot 2026-09-07 16-47-37.png").read_bytes() == b"PNG_SHOT1"
    assert (assets_dir / "music" / "sewers_1.mp3").read_bytes() == b"MP3_SEWERS_1"
    assert (assets_dir / "music" / "boss_1.mp3").read_bytes() == b"MP3_BOSS_1"
    assert not (assets_dir / "music" / "XRECODE3_Win64").exists()

    sounds_dir = fx["dest_root"] / "companion" / "assets" / "sounds"
    assert (sounds_dir / "ShatterEvent1.mp3").read_bytes() == b"ORIG_SHATTER"
    for sname in migrate_v1.CANONICAL_SOUND_FILENAMES:
        assert (sounds_dir / sname).is_file()

    # 2. Verify OBS sanitization & zero leaks
    obs_out = fx["dest_root"] / "stack" / "obs"
    assert not (obs_out / "basic" / "profiles" / "SPD" / "service.json").exists()
    assert not (obs_out / "basic" / "profiles" / "SPD" / "service.json.bak").exists()
    assert not (obs_out / "basic" / "profiles" / "SPD" / "recordEncoder.json.bak").exists()

    scene_text = (obs_out / "New_for_32.json").read_text(encoding="utf-8")
    assert "fakeuser" not in scene_text
    assert "LIVE_SECRET_TOKEN_XYZ123" not in scene_text
    assert "SWITCHER_SECRET_PASSWORD" not in scene_text
    assert "{{CASTERLABS_AUTH}}" in scene_text
    assert "{{ROOT}}/stack/assets/game maks.png" in scene_text
    assert "{{ROOT}}/stack/assets/mask inv 1.png" in scene_text
    assert "{{ROOT}}/stack/assets/music" in scene_text
    assert "{{ROOT}}/stack/assets/mrbeast.png" in scene_text
    assert "{{ROOT}}/stack/assets/Screenshot 2026-09-07 16-47-37.png" in scene_text
    scene_json = json.loads(scene_text)
    assert "advanced-scene-switcher" not in scene_json["modules"]
    # USB hardware device ID preserved
    facecam = [s for s in scene_json["sources"] if s["name"] == "Facecam"][0]
    assert "usb#" in facecam["settings"]["video_device_id"].lower()

    basic_ini_text = (obs_out / "basic" / "profiles" / "SPD" / "basic.ini").read_text(encoding="utf-8")
    assert "FAKE_REFRESH_TOKEN" not in basic_ini_text
    assert "FAKE_OAUTH_TOKEN" not in basic_ini_text
    assert "ABCD1234EFGH5678" not in basic_ini_text
    assert "[Twitch]" not in basic_ini_text
    assert "[Auth]" not in basic_ini_text
    assert "fakeuser" not in basic_ini_text
    assert "FilePath={{ROOT}}/runtime/recordings" in basic_ini_text
    assert "RecFilePath={{ROOT}}/runtime/recordings" in basic_ini_text
    assert "FFFilePath={{ROOT}}/runtime/recordings" in basic_ini_text
    assert "BaseCX=1920" in basic_ini_text

    ws_cfg = json.loads(
        (obs_out / "plugin_config" / "obs-websocket" / "config.json").read_text(encoding="utf-8")
    )
    assert ws_cfg["server_password"] == "{{OBS_WS_PASSWORD}}"

    # 3. Verify SQLite DB directly through HubDatabase async repository
    db_path = fx["dest_root"] / "runtime" / "data" / "hub.db"
    assert db_path.is_file()

    async def _verify_via_hub_db() -> None:
        db = HubDatabase(db_path)
        await db.connect()
        try:
            # Viewers: normal row + legacy pts < donor_pts row + global -> twitch adoption
            alice = await db.get_viewer("twitch", "Alice")
            assert alice is not None
            assert alice["platform"] == "twitch"
            assert alice["chat_points"] == 300  # 500 - 200
            assert alice["donor_points"] == 200
            assert alice["role"] == "helper"
            assert alice["sprint_xp"] == 120
            assert alice["total_summons"] == 14

            bob = await db.get_viewer("youtube", "legacybob")
            assert bob is not None
            assert bob["chat_points"] == 300  # legacy pts < donor_pts -> kept chat=300
            assert bob["donor_points"] == 346

            # Economy config (includes bestiary_config & earnings_config)
            eco = await db.get_economy_config()
            assert eco["cost_per_gold"] == 7
            assert eco["bestiary_config"]["summon_exp_multiplier"] == 1.25
            assert eco["earnings_config"]["active_month"] == "2026-12"
            assert eco["earnings_config"]["goal_cents"] == 20000

            # Active promos + global settings
            pg = await db.get_promo_globals()
            assert pg["spend_enabled"] is False
            assert pg["double_points_until_ts"] == 1999999888
            assert pg["default_free_minutes"] == 7
            promos = await db.get_free_promos()
            assert promos["cost_per_monster.rat"] == 1999999999

            # Earnings events
            dec_events = await db.list_earnings_events("2026-12")
            assert len(dec_events) == 2
            assert sum(e["amount_cents"] for e in dec_events) == 1500
            nov_events = await db.list_earnings_events("2026-11")
            assert len(nov_events) == 2  # 1 original + 1 reconcile
            assert sum(e["amount_cents"] for e in nov_events) == 2500

            # Bestiary state
            bstate = await db.get_bestiary_value("current")
            assert bstate["level"] == 2
            assert bstate["bar_xp"] == 850
            assert bstate["session_summon_counts"]["Alice"] == 14
            assert bstate["session_summon_counts"]["Charlie"] == 3

            # Companion profiles (zero secrets leaked!)
            active_prof = await db.get_active_profile()
            assert active_prof["profile_name"] == "default"
            assert active_prof["revision"] == 42
            assert active_prof["settings"]["audio"]["output_device"] == "Focusrite USB Audio"
            assert active_prof["settings"]["audio"]["volume"] == 0.85
            dumped_settings = json.dumps(active_prof["settings"])
            assert "SUPER_SECRET_OBS_PW" not in dumped_settings
            assert "SECRET_TWITCH" not in dumped_settings
            assert "DO_NOT_IMPORT" not in dumped_settings
            assert "AIzaFAKEKEY" not in dumped_settings
            profiles = await db.list_profiles()
            assert {p["profile_name"] for p in profiles} == {"default", "mainWaudio"}

            # OBS UI rules
            inv = await db.get_obs_rule("inv_layout")
            assert inv["crop_top_closed"] == 683
            assert "obs_ws_url" not in inv
            acts = await db.get_obs_rule("ui_actions")
            assert len(acts["actions"]) == 1
            assert "obs_ws_url" not in acts

            # Counters state
            assert await db.get_counter("total_fard") == 2021
            assert await db.get_counter("nine_challenge_deaths") == 1649
            score = await db.get_counter("streamer_chat_score")
            assert score["streamer"] == 12
            assert score["chat"] == 34
            hero = await db.get_counter("hero_name_state")
            assert hero["current"] == "RatKing"
            assert hero["blocklist"] == ["badword1", "badword2"]
            assert hero["winners"] == ["alice"]
        finally:
            await db.close()

    asyncio.run(_verify_via_hub_db())


def test_migration_is_idempotent(tmp_path: Path) -> None:
    fx = _build_synthetic_fixture(tmp_path)
    kwargs: dict[str, Any] = dict(
        v1_root=fx["v1_root"],
        obs_config_dir=fx["obs_dir"],
        dest_root=fx["dest_root"],
        asset_search_dirs=[fx["assets_src"]],
        sounds_sources=[fx["sounds_src"]],
        godot_userdata_dir=fx["godot_dir"],
        dry_run=False,
    )
    r1 = migrate_v1.run_migration(**kwargs)
    r2 = migrate_v1.run_migration(**kwargs)

    assert r1.audit_passed and r2.audit_passed

    db_path = fx["dest_root"] / "runtime" / "data" / "hub.db"
    conn = sqlite3.connect(str(db_path))
    try:
        assert conn.execute("SELECT COUNT(*) FROM viewers").fetchone()[0] == 3
        assert conn.execute("SELECT COUNT(*) FROM earnings_events").fetchone()[0] == 4
        assert conn.execute("SELECT COUNT(*) FROM companion_profiles").fetchone()[0] == 2
        assert conn.execute("SELECT COUNT(*) FROM companion_profiles WHERE is_active = 1").fetchone()[0] == 1
        assert conn.execute("SELECT COUNT(*) FROM obs_ui_rules").fetchone()[0] == 2
    finally:
        conn.close()


def test_audit_obs_files_catches_all_leak_classes() -> None:
    # 1. service.json forbidden
    assert migrate_v1.audit_obs_files({"stack/obs/basic/profiles/SPD/service.json": "{}"})
    # 2. User path leak (forward and backward slashes)
    assert migrate_v1.audit_obs_files({"stack/obs/New_for_32.json": '{"file": "C:/Users/alice/foo.png"}'})
    assert migrate_v1.audit_obs_files({"stack/obs/basic.ini": r"FilePath=C:\Users\alice\Videos"})
    # 3. Live Casterlabs authorization token
    assert migrate_v1.audit_obs_files(
        {"stack/obs/New_for_32.json": '{"url": "https://widgets.casterlabs.co/?authorization=REALTOKEN"}'}
    )
    # 4. Placeholder Casterlabs token passes
    assert (
        migrate_v1.audit_obs_files(
            {
                "stack/obs/New_for_32.json": '{"url": "https://widgets.casterlabs.co/?authorization={{CASTERLABS_AUTH}}"}'
            }
        )
        == []
    )
    # 5. Live OBS WS password caught; placeholder passes
    assert migrate_v1.audit_obs_files(
        {"stack/obs/plugin_config/obs-websocket/config.json": '{"server_password": "secret123"}'}
    )
    assert (
        migrate_v1.audit_obs_files(
            {"stack/obs/plugin_config/obs-websocket/config.json": '{"server_password": "{{OBS_WS_PASSWORD}}"}'}
        )
        == []
    )
    # 6. INI OAuth tokens / CookieId caught
    assert migrate_v1.audit_obs_files({"stack/obs/basic.ini": "RefreshToken=abc123\n"})
    assert migrate_v1.audit_obs_files({"stack/obs/basic.ini": "CookieId=deadbeef\n"})


def test_migrate_script_has_no_hardcoded_user_paths() -> None:
    """AGENTS.md Rule #3: scripts/migrate_v1.py must never hardcode machine user paths."""
    src = (REPO_ROOT / "scripts" / "migrate_v1.py").read_text(encoding="utf-8")
    assert not re.search(r"[A-Za-z]:[/\\]{1,2}Users[/\\]{1,2}[A-Za-z0-9_.-]+", src)
