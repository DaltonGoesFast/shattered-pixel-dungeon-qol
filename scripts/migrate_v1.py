#!/usr/bin/env python3
"""
One-time v1 -> 2.0 migration tool for SPD Stream Ecosystem 2.0.

Imports v1 state (Lastest UI/ + optional Godot companion_settings.cfg) into
Hub SQLite (`runtime/data/hub.db`), copies external stream assets into
`stack/assets/` and sound effects into `companion/assets/sounds/`, and
sanitizes OBS Studio 32.2.2 scene/profile templates into `stack/obs/` with
zero secrets or machine-specific paths.

All source paths are strictly READ-ONLY. Supports `--dry-run` and explicit
CLI path overrides for isolated testing.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import sqlite3
import sys
import time
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any


# ---------------------------------------------------------------------------
# Constants & Canonical Asset Inventories (zero machine-specific paths!)
# ---------------------------------------------------------------------------

CANONICAL_ASSET_FILENAMES = (
    "game maks.png",
    "mask inv 1.png",
)

CANONICAL_SOUND_FILENAMES = (
    "fart-with-reverb.mp3",
    "teleport.mp3",
    "mimic.mp3",
    "tik-tok-button.mp3",
    "levelup.mp3",
    "alert.mp3",
    "badge.mp3",
    "gold.mp3",
)

AUDIO_EXTENSIONS = {".mp3", ".wav", ".ogg", ".flac", ".m4a"}

OBS_EXCLUDED_PROFILE_FILES = {
    "service.json",
    "service.json.bak",
}

OBS_STRIP_INI_SECTIONS = {
    "twitch",
    "youtube",
    "auth",
    "oauth",
    "facebook",
    "restream",
}

OBS_STRIP_INI_KEY_PATTERNS = (
    re.compile(r"token", re.IGNORECASE),
    re.compile(r"cookie", re.IGNORECASE),
    re.compile(r"password", re.IGNORECASE),
    re.compile(r"secret", re.IGNORECASE),
    re.compile(r"stream_?key", re.IGNORECASE),
    re.compile(r"api_?key", re.IGNORECASE),
)

OBS_PATH_INI_KEYS = {
    "filepath",
    "recfilepath",
    "fffilepath",
}

# Hardware device IDs in OBS (e.g. "Elgato Facecam:\\?\usb#...", JSON-escaped as \\\\?\\usb#)
HARDWARE_DEVICE_ID_RE = re.compile(r"\\{2,4}\?\\{1,2}usb#", re.IGNORECASE)
WINDOWS_ABS_PATH_RE = re.compile(r"^[A-Za-z]:[/\\]")
ANY_WINDOWS_ABS_PATH_RE = re.compile(r"(?<![A-Za-z0-9_])[A-Za-z]:(?:\\{1,2}|/)[^\s\"'<>|]+")
USER_PATH_LEAK_RE = re.compile(r"(?<![A-Za-z0-9_])[A-Za-z]:(?:\\{1,2}|/)Users(?:\\{1,2}|/)", re.IGNORECASE)
CASTERLABS_AUTH_RE = re.compile(r"(authorization=)([^&\"'\s]+)", re.IGNORECASE)
URL_SECRET_PARAM_RE = re.compile(
    r"((?:authorization|access_token|token|api_key|stream_key)=)([^&\"'\s]+)",
    re.IGNORECASE,
)

# Safe non-secret [network] keys retained from v1 companion settings.
SAFE_COMPANION_NETWORK_KEYS = {
    "bestiary_hud_enabled",
    "obs_log_program_scene",
    "obs_main_scene_name",
    "obs_pause_scene_name",
    "obs_scene_sync_enabled",
    "summon_march_enabled",
    "summon_march_skip_backlog",
}

COMPANION_SECRET_KEY_SUBSTRINGS = (
    "password",
    "secret",
    "token",
    "api_key",
    "client_id",
    "casterlabs_url",
    "file_path",
    "http_url",
    "fallback_url",
    "base_url",
)


class SecretLeakError(RuntimeError):
    """Raised when a secret, stream key, or absolute machine path survives sanitization."""


@dataclass
class MigrationReport:
    dry_run: bool
    v1_root: str
    obs_config_dir: str
    dest_root: str
    db_path: str
    db_counts: dict[str, int] = field(default_factory=dict)
    assets_copied: list[str] = field(default_factory=list)
    music_copied: list[str] = field(default_factory=list)
    sounds_copied: list[str] = field(default_factory=list)
    obs_files_written: list[str] = field(default_factory=list)
    obs_paths_rewritten: list[dict[str, str]] = field(default_factory=list)
    obs_tokens_redacted: int = 0
    obs_excluded_files: list[str] = field(default_factory=list)
    warnings: list[str] = field(default_factory=list)
    audit_passed: bool = False
    audit_findings: list[str] = field(default_factory=list)

    def to_dict(self) -> dict[str, Any]:
        return {
            "dry_run": self.dry_run,
            "v1_root": self.v1_root,
            "obs_config_dir": self.obs_config_dir,
            "dest_root": self.dest_root,
            "db_path": self.db_path,
            "db_counts": self.db_counts,
            "assets_copied": self.assets_copied,
            "music_copied": self.music_copied,
            "sounds_copied": self.sounds_copied,
            "obs_files_written": self.obs_files_written,
            "obs_paths_rewritten": self.obs_paths_rewritten,
            "obs_tokens_redacted": self.obs_tokens_redacted,
            "obs_excluded_files": self.obs_excluded_files,
            "warnings": self.warnings,
            "audit_passed": self.audit_passed,
            "audit_findings": self.audit_findings,
        }


# ---------------------------------------------------------------------------
# Dynamic Default Path Discovery (AGENTS.md Rule #3 — zero hardcoded paths)
# ---------------------------------------------------------------------------

def default_dest_root() -> Path:
    return Path(__file__).resolve().parents[1]


def default_v1_root(dest_root: Path) -> Path:
    return dest_root.parent / "shattered-pixel-dungeon-qol"


def default_obs_config_dir() -> Path:
    return (
        Path.home()
        / "Documents"
        / "OBS files"
        / "OBS-Studio-32.2.2-Windows-x64"
        / "config"
        / "obs-studio"
    )


def default_asset_search_dirs() -> list[Path]:
    home = Path.home()
    return [
        home / "Pictures" / "!Stream Assets",
        home / "Pictures",
        home / "Videos",
        home / "Documents" / "My Games" / "SPD assets" / "assets",
    ]


def default_sounds_sources() -> list[Path]:
    home = Path.home()
    return [
        home / "Documents" / "Sounds",
        home / "Documents" / "My Games" / "SPD assets" / "assets" / "sounds",
    ]


def default_godot_userdata_dir() -> Path | None:
    appdata = os.environ.get("APPDATA", "").strip()
    if appdata:
        return Path(appdata) / "Godot" / "app_userdata" / "SPD Companion 3"
    return Path.home() / ".local" / "share" / "godot" / "app_userdata" / "SPD Companion 3"


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def read_json_file(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8-sig"))


def copy_file_idempotent(src: Path, dst: Path, dry_run: bool) -> bool:
    """Copy src -> dst unless dst already has identical bytes. Returns True if copied/planned."""
    if not dry_run:
        dst.parent.mkdir(parents=True, exist_ok=True)
        if dst.exists() and dst.stat().st_size == src.stat().st_size:
            if dst.read_bytes() == src.read_bytes():
                return True
        shutil.copy2(src, dst)
    return True


def _strip_quotes(val: str) -> str:
    s = val.strip()
    if len(s) >= 2 and s[0] == '"' and s[-1] == '"':
        return s[1:-1]
    return s


def parse_godot_cfg(path: Path) -> dict[str, dict[str, Any]]:
    """Minimal safe parser for Godot ConfigFile (.cfg) covering strings, bools, numbers."""
    result: dict[str, dict[str, Any]] = {}
    current_section: str | None = None
    for raw_line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
        line = raw_line.strip()
        if not line or line.startswith(";") or line.startswith("#"):
            continue
        if line.startswith("[") and line.endswith("]"):
            current_section = line[1:-1].strip()
            result.setdefault(current_section, {})
            continue
        if "=" in line and current_section is not None:
            key, raw_val = line.split("=", 1)
            key = key.strip()
            raw_val = raw_val.strip()
            val: Any = raw_val
            if raw_val == "true":
                val = True
            elif raw_val == "false":
                val = False
            elif raw_val.startswith('"') and raw_val.endswith('"'):
                try:
                    val = json.loads(raw_val)
                except json.JSONDecodeError:
                    val = _strip_quotes(raw_val)
            else:
                try:
                    val = int(raw_val)
                except ValueError:
                    try:
                        val = float(raw_val)
                    except ValueError:
                        val = raw_val
            result[current_section][key] = val
    return result


# ---------------------------------------------------------------------------
# v1 File Parsers (Lastest UI/ — STRICTLY READ-ONLY)
# ---------------------------------------------------------------------------

def parse_viewer_points(path: Path) -> list[dict[str, Any]]:
    """
    Parse v1 `viewer_points.txt`.

    Format: `username|pts|last_activity_ts|donation_pts|role`
    In v1 (`points_command.py`):
      - Normal rows store `pts` = total (chat + donation), so `chat_points = max(0, pts - donation_pts)`.
      - Legacy edge case: if `donation_pts > 0 and pts < donation_pts`, `pts` was chat-only,
        so `chat_points = pts` and `donor_points = donation_pts`.
    Either way, `chat_points + donor_points == effective_total(pts, donation_pts)`.
    """
    if not path.exists():
        return []
    viewers: dict[str, dict[str, Any]] = {}
    for raw_line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) < 3:
            continue
        username_raw = parts[0].strip()
        if not username_raw:
            continue
        username_lower = username_raw.lower()
        try:
            pts = max(0, int(parts[1]))
            last_ts = max(0, int(parts[2]))
            donation_pts = max(0, int(parts[3])) if len(parts) >= 4 and parts[3].strip() else 0
        except ValueError:
            continue
        role = parts[4].strip() if len(parts) >= 5 else ""
        if role not in ("helper", "hurter"):
            role = ""
        if donation_pts > 0 and pts < donation_pts:
            chat_points = pts
        else:
            chat_points = max(0, pts - donation_pts)
        viewers[username_lower] = {
            "username_lower": username_lower,
            "username": username_raw,
            "chat_points": chat_points,
            "donor_points": donation_pts,
            "last_activity_ts": last_ts,
            "role": role,
        }
    return list(viewers.values())


def parse_points_config(v1_ui: Path) -> dict[str, Any]:
    """Parse `points_config.json` (and optional `bestiary_config.json`)."""
    cfg_path = v1_ui / "points_config.json"
    config: dict[str, Any] = {}
    if cfg_path.exists():
        data = read_json_file(cfg_path)
        if isinstance(data, dict):
            config = data
    bestiary_cfg_path = v1_ui / "bestiary_config.json"
    if bestiary_cfg_path.exists():
        bdata = read_json_file(bestiary_cfg_path)
        if isinstance(bdata, dict):
            config["bestiary_config"] = bdata
    return config


def parse_monthly_earnings(path: Path) -> dict[str, Any]:
    """
    Parse `monthly_earnings.json` into metadata + normalized event rows.
    If a month has total_cents that exceeds the sum of its recorded events
    (e.g. legacy aggregate-only month), synthesizes a deterministic manual
    adjustment event so totals are preserved.
    """
    if not path.exists():
        return {"meta": {}, "events": []}
    data = read_json_file(path)
    meta = {
        "active_month": str(data.get("active_month") or ""),
        "auto_rollover": bool(data.get("auto_rollover", True)),
        "goal_cents": int(data.get("goal_cents", 10000)),
        "pricing": data.get("pricing") or {},
        "updated_at": data.get("updated_at") or 0,
    }
    events: list[dict[str, Any]] = []
    months = data.get("months") or {}
    for month_key, month_val in sorted(months.items()):
        if not isinstance(month_val, dict):
            continue
        raw_events = month_val.get("events") or []
        sum_cents = 0
        for idx, ev in enumerate(raw_events):
            if not isinstance(ev, dict):
                continue
            cents = int(ev.get("cents", ev.get("amount_cents", 0)) or 0)
            sum_cents += cents
            ts_val = int(float(ev.get("ts", 0) or 0))
            platform = str(ev.get("platform") or "manual").lower()
            if platform not in ("youtube", "twitch", "tiktok", "manual"):
                platform = "manual"
            kind = str(ev.get("kind") or "manual").lower()
            donor_name = str(ev.get("username") or ev.get("donor_name") or "").strip()
            meta_obj = {
                "currency": ev.get("currency", "USD"),
                "count": int(ev.get("count", 1) or 1),
                "paid_months": int(ev.get("paid_months", 1) or 1),
                "tier": str(ev.get("tier") or ""),
                "source": str(ev.get("source") or "v1_import"),
                "native_cents": int(ev.get("native_cents", cents) or cents),
                "v1_import_key": f"{month_key}:{idx}:{ts_val}:{platform}:{kind}:{donor_name.lower()}:{cents}",
            }
            events.append(
                {
                    "month_key": str(month_key),
                    "platform": platform,
                    "kind": kind,
                    "donor_name": donor_name,
                    "amount_cents": cents,
                    "meta_json": meta_obj,
                    "created_ts": ts_val,
                }
            )
        declared_total = int(month_val.get("total_cents", 0) or 0)
        if declared_total > sum_cents:
            diff = declared_total - sum_cents
            events.append(
                {
                    "month_key": str(month_key),
                    "platform": "manual",
                    "kind": "manual",
                    "donor_name": "",
                    "amount_cents": diff,
                    "meta_json": {
                        "source": "v1_balance_reconcile",
                        "v1_import_key": f"{month_key}:reconcile:{diff}",
                    },
                    "created_ts": int(float(data.get("updated_at") or time.time())),
                }
            )
    return {"meta": meta, "events": events}


def parse_bestiary_state(v1_ui: Path) -> dict[str, Any]:
    """Combine `bestiary_state.json` and `summon_session_counts.json`."""
    state: dict[str, Any] = {}
    bs_path = v1_ui / "bestiary_state.json"
    if bs_path.exists():
        raw = read_json_file(bs_path)
        if isinstance(raw, dict):
            state = dict(raw)
    counts_path = v1_ui / "summon_session_counts.json"
    if counts_path.exists():
        counts = read_json_file(counts_path)
        if isinstance(counts, dict):
            merged = dict(state.get("session_summon_counts") or {})
            for user, count in counts.items():
                try:
                    c_int = int(count)
                except (TypeError, ValueError):
                    continue
                merged[str(user)] = max(int(merged.get(str(user), 0) or 0), c_int)
            state["session_summon_counts"] = merged
    return state


def parse_counters_state(v1_ui: Path) -> dict[str, Any]:
    """Parse counters, hero name state/blocklist, session state, promos, spend flag."""
    counters: dict[str, Any] = {
        "total_fard": 0,
        "nine_challenge_deaths": 0,
        "streamer_chat_score": {"streamer": 0, "chat": 0},
        "hero_name_blocklist": [],
        "hero_name_state": {},
        "session_state": {},
        "free_until": {},
        "spend_enabled": True,
        "double_points_end_ts": 0,
    }

    fard_path = v1_ui / "totalfard.txt"
    if fard_path.exists():
        txt = fard_path.read_text(encoding="utf-8-sig", errors="replace").strip()
        try:
            counters["total_fard"] = int(txt)
        except ValueError:
            pass

    deaths_path = v1_ui / "nine_challenge_deaths.json"
    if deaths_path.exists():
        d = read_json_file(deaths_path)
        if isinstance(d, dict):
            counters["nine_challenge_deaths"] = int(d.get("count", 0) or 0)

    score_path = v1_ui / "streamer_chat_score.json"
    if score_path.exists():
        s = read_json_file(score_path)
        if isinstance(s, dict):
            counters["streamer_chat_score"] = {
                "streamer": int(s.get("streamer", 0) or 0),
                "chat": int(s.get("chat", 0) or 0),
                "session_start": s.get("session_start", ""),
                "streamer_label": s.get("streamer_label", "Streamer"),
                "chat_label": s.get("chat_label", "Chat"),
            }

    blocklist_path = v1_ui / "hero_name_blocklist.txt"
    if blocklist_path.exists():
        terms: list[str] = []
        for raw_line in blocklist_path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
            line = raw_line.strip()
            if line and not line.startswith("#"):
                terms.append(line.lower())
        counters["hero_name_blocklist"] = terms

    hero_state: dict[str, Any] = {
        "current": "",
        "poll_active": False,
        "poll": None,
        "pot": {},
        "winners": [],
        "blocklist": counters["hero_name_blocklist"],
    }
    winner_path = v1_ui / "hero_name_winner.txt"
    if winner_path.exists():
        hero_state["current"] = winner_path.read_text(encoding="utf-8-sig", errors="replace").strip()
    pot_path = v1_ui / "hero_name_pot.json"
    if pot_path.exists():
        pot_data = read_json_file(pot_path)
        if isinstance(pot_data, dict):
            hero_state["pot"] = pot_data
    winners_path = v1_ui / "hero_name_winners.json"
    if winners_path.exists():
        w_data = read_json_file(winners_path)
        if isinstance(w_data, dict) and isinstance(w_data.get("usernames"), list):
            hero_state["winners"] = [str(u) for u in w_data["usernames"]]
        elif isinstance(w_data, list):
            hero_state["winners"] = [str(u) for u in w_data]
    poll_path = v1_ui / "hero_name_poll_state.json"
    if poll_path.exists():
        p_data = read_json_file(poll_path)
        if isinstance(p_data, dict):
            is_open = str(p_data.get("status", "")).lower() in ("open", "active") and not p_data.get("closed_at")
            hero_state["poll_active"] = bool(is_open)
            hero_state["poll"] = p_data if is_open else None
    counters["hero_name_state"] = hero_state

    # Default free promo duration (from v1 streamdeck_free_duration.txt if present)
    counters["default_free_minutes"] = 5
    dur_path = v1_ui / "streamdeck_free_duration.txt"
    if dur_path.exists():
        try:
            dur_val = int(dur_path.read_text(encoding="utf-8-sig", errors="replace").strip())
            if 1 <= dur_val <= 1440:
                counters["default_free_minutes"] = dur_val
        except ValueError:
            pass

    session_path = v1_ui / "session_state.json"
    if session_path.exists():
        ss = read_json_file(session_path)
        if isinstance(ss, dict):
            counters["session_state"] = ss

    free_until_path = v1_ui / "free_until.json"
    if free_until_path.exists():
        fu = read_json_file(free_until_path)
        if isinstance(fu, dict):
            counters["free_until"] = fu

    spend_disabled_path = v1_ui / "spend_disabled.txt"
    if spend_disabled_path.exists():
        val = spend_disabled_path.read_text(encoding="utf-8-sig", errors="replace").strip().lower()
        counters["spend_enabled"] = val not in ("1", "true", "yes", "disabled")

    dp_path = v1_ui / "double_points_end.txt"
    if dp_path.exists():
        txt = dp_path.read_text(encoding="utf-8-sig", errors="replace").strip()
        try:
            counters["double_points_end_ts"] = int(float(txt))
        except ValueError:
            pass

    return counters


def sanitize_companion_settings(
    raw_settings: dict[str, Any],
    fallback_audio: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """
    Normalize companion settings to v2 shape (`ui`, `ui_vertical`, `audio`, safe `network`),
    stripping all v1 secrets (OBS WS password, Twitch/YouTube/Casterlabs keys, file paths).
    """
    ui_in = dict(raw_settings.get("ui") or {})
    ui_vert_in = dict(raw_settings.get("ui_vertical") or {})
    net_in = dict(raw_settings.get("network") or {})
    audio_in = dict(raw_settings.get("audio") or {})

    def _is_secret_key(k: str) -> bool:
        kl = k.lower()
        return any(sub in kl for sub in COMPANION_SECRET_KEY_SUBSTRINGS)

    safe_net = {
        k: v
        for k, v in net_in.items()
        if k in SAFE_COMPANION_NETWORK_KEYS and not _is_secret_key(k)
    }
    safe_ui = {k: v for k, v in ui_in.items() if not _is_secret_key(k)}
    safe_vert = {k: v for k, v in ui_vert_in.items() if not _is_secret_key(k)}

    audio: dict[str, Any] = {
        "output_device": "Default",
        "volume": 1.0,
        "mute": False,
        "shatter_sfx_enabled": True,
    }
    if fallback_audio:
        audio.update({k: v for k, v in fallback_audio.items() if v is not None})
    # Pull legacy audio keys from [ui] if present
    if "audio_output_device" in safe_ui and safe_ui["audio_output_device"]:
        audio["output_device"] = str(safe_ui["audio_output_device"])
    if "audio_volume" in safe_ui:
        try:
            audio["volume"] = float(safe_ui["audio_volume"])
        except (TypeError, ValueError):
            pass
    if "audio_mute" in safe_ui:
        audio["mute"] = bool(safe_ui["audio_mute"])
    if "shatter_sfx_enabled" in safe_ui:
        audio["shatter_sfx_enabled"] = bool(safe_ui["shatter_sfx_enabled"])
    # Explicit audio dict wins
    for k in ("output_device", "volume", "mute", "shatter_sfx_enabled"):
        if k in audio_in and audio_in[k] is not None:
            audio[k] = audio_in[k]

    return {
        "network": safe_net,
        "ui": safe_ui,
        "ui_vertical": safe_vert,
        "audio": audio,
    }


def parse_companion_profiles(
    v1_ui: Path,
    godot_userdata_dir: Path | None = None,
) -> list[dict[str, Any]]:
    """
    Parse `companion_settings_remote.json`, `companion_settings_presets/*.json`,
    and optional Godot `companion_settings.cfg` / `profiles/*.cfg` (stripped of secrets).
    """
    profiles: dict[str, dict[str, Any]] = {}
    fallback_audio: dict[str, Any] = {}

    if godot_userdata_dir and godot_userdata_dir.exists():
        cfg_path = godot_userdata_dir / "companion_settings.cfg"
        if cfg_path.exists():
            parsed_cfg = parse_godot_cfg(cfg_path)
            ui_sec = parsed_cfg.get("ui") or {}
            if "audio_output_device" in ui_sec:
                fallback_audio["output_device"] = str(ui_sec["audio_output_device"])
            if "audio_volume" in ui_sec:
                try:
                    fallback_audio["volume"] = float(ui_sec["audio_volume"])
                except (TypeError, ValueError):
                    pass
            if "audio_mute" in ui_sec:
                fallback_audio["mute"] = bool(ui_sec["audio_mute"])
            if "shatter_sfx_enabled" in ui_sec:
                fallback_audio["shatter_sfx_enabled"] = bool(ui_sec["shatter_sfx_enabled"])
            # Fallback default profile if remote JSON doesn't exist
            profiles["default"] = {
                "profile_name": "default",
                "is_active": True,
                "revision": 1,
                "settings": sanitize_companion_settings(parsed_cfg, fallback_audio),
                "updated_ts": int(cfg_path.stat().st_mtime),
            }
        local_profiles_dir = godot_userdata_dir / "profiles"
        if local_profiles_dir.exists():
            for pcfg in sorted(local_profiles_dir.glob("*.cfg")):
                pname = pcfg.stem
                parsed_p = parse_godot_cfg(pcfg)
                profiles[pname] = {
                    "profile_name": pname,
                    "is_active": False,
                    "revision": 1,
                    "settings": sanitize_companion_settings(parsed_p, fallback_audio),
                    "updated_ts": int(pcfg.stat().st_mtime),
                }

    remote_path = v1_ui / "companion_settings_remote.json"
    if remote_path.exists():
        remote_data = read_json_file(remote_path)
        raw_settings = remote_data.get("settings") if isinstance(remote_data, dict) else {}
        if isinstance(raw_settings, dict):
            updated_ts = int(float(remote_data.get("updated_at") or time.time()))
            profiles["default"] = {
                "profile_name": "default",
                "is_active": True,
                "revision": max(1, int(remote_data.get("revision") or 1)),
                "settings": sanitize_companion_settings(raw_settings, fallback_audio),
                "updated_ts": updated_ts,
            }

    presets_dir = v1_ui / "companion_settings_presets"
    if presets_dir.exists():
        for preset_file in sorted(presets_dir.glob("*.json")):
            pdata = read_json_file(preset_file)
            if not isinstance(pdata, dict):
                continue
            pname = str(pdata.get("name") or preset_file.stem).strip() or preset_file.stem
            raw_s = pdata.get("settings") if isinstance(pdata.get("settings"), dict) else pdata
            profiles[pname] = {
                "profile_name": pname,
                "is_active": False,
                "revision": 1,
                "settings": sanitize_companion_settings(raw_s, fallback_audio),
                "updated_ts": int(preset_file.stat().st_mtime),
            }

    # Ensure exactly one active profile ("default" if present, else first)
    if profiles and not any(p["is_active"] for p in profiles.values()):
        first_key = "default" if "default" in profiles else next(iter(profiles))
        profiles[first_key]["is_active"] = True

    return list(profiles.values())


def parse_obs_ui_rules(v1_ui: Path) -> dict[str, Any]:
    """Parse `obs_inv_layout.json` (fallback `.example.json`) + `obs_ui_actions.json`."""
    inv_layout: dict[str, Any] = {}
    for candidate in ("obs_inv_layout.json", "obs_inv_layout.example.json"):
        p = v1_ui / candidate
        if p.exists():
            data = read_json_file(p)
            if isinstance(data, dict):
                inv_layout = {k: v for k, v in data.items() if k != "obs_ws_url"}
                break

    ui_actions: dict[str, Any] = {}
    for candidate in ("obs_ui_actions.json", "obs_ui_actions.example.json"):
        p = v1_ui / candidate
        if p.exists():
            data = read_json_file(p)
            if isinstance(data, dict):
                ui_actions = {k: v for k, v in data.items() if k != "obs_ws_url"}
                break

    return {
        "inv_layout": inv_layout,
        "ui_actions": ui_actions,
    }


# ---------------------------------------------------------------------------
# External Asset & Companion Sound Copier
# ---------------------------------------------------------------------------

def _find_file_in_dirs(filename: str, search_dirs: list[Path]) -> Path | None:
    target_lower = filename.lower()
    for base in search_dirs:
        if not base.exists():
            continue
        direct = base / filename
        if direct.is_file():
            return direct
        # Check immediate subdirectories (e.g. "alert sounds", "good sounds")
        for child in base.iterdir():
            if child.is_file() and child.name.lower() == target_lower:
                return child
            if child.is_dir():
                nested = child / filename
                if nested.is_file():
                    return nested
    return None


def _find_music_dir(search_dirs: list[Path]) -> Path | None:
    for base in search_dirs:
        if not base.exists():
            continue
        if base.is_dir() and base.name.lower() == "music":
            return base
        cand = base / "music"
        if cand.is_dir():
            return cand
    return None


def copy_music_folder(
    src_music_dir: Path,
    dest_music_dir: Path,
    dry_run: bool,
    report: MigrationReport,
) -> int:
    """Copy audio tracks from src_music_dir into dest_music_dir (skipping non-audio tools)."""
    copied = 0
    if not src_music_dir.is_dir():
        return 0
    for item in sorted(src_music_dir.iterdir()):
        if item.is_file() and item.suffix.lower() in AUDIO_EXTENSIONS:
            dst = dest_music_dir / item.name
            copy_file_idempotent(item, dst, dry_run)
            rel = f"stack/assets/music/{item.name}"
            if rel not in report.music_copied:
                report.music_copied.append(rel)
            copied += 1
    return copied


def copy_external_assets_and_sounds(
    dest_root: Path,
    asset_search_dirs: list[Path],
    sounds_sources: list[Path],
    dry_run: bool,
    report: MigrationReport,
) -> None:
    assets_dest = dest_root / "stack" / "assets"
    sounds_dest = dest_root / "companion" / "assets" / "sounds"

    # 1. Canonical masks into stack/assets/
    for fname in CANONICAL_ASSET_FILENAMES:
        src = _find_file_in_dirs(fname, asset_search_dirs)
        if src is not None:
            copy_file_idempotent(src, assets_dest / fname, dry_run)
            rel = f"stack/assets/{fname}"
            if rel not in report.assets_copied:
                report.assets_copied.append(rel)
        else:
            report.warnings.append(f"Canonical asset not found in search dirs: {fname}")

    # 2. Music folder into stack/assets/music/
    music_dir = _find_music_dir(asset_search_dirs)
    if music_dir is not None:
        copy_music_folder(music_dir, assets_dest / "music", dry_run, report)
    else:
        report.warnings.append("Music directory not found in asset search dirs")

    # 3. Companion SFX into companion/assets/sounds/
    for sname in CANONICAL_SOUND_FILENAMES:
        src = _find_file_in_dirs(sname, sounds_sources)
        if src is not None:
            copy_file_idempotent(src, sounds_dest / sname, dry_run)
            rel = f"companion/assets/sounds/{sname}"
            if rel not in report.sounds_copied:
                report.sounds_copied.append(rel)
        else:
            report.warnings.append(f"Optional/canonical sound not found: {sname}")


# ---------------------------------------------------------------------------
# OBS 32.2.2 Sanitizer & Secret/Path Leak Auditor
# ---------------------------------------------------------------------------

def _sanitize_url(url: str) -> tuple[str, int]:
    """Replace Casterlabs authorization=... (and any secret query params) with placeholders."""
    redactions = 0

    def _repl(match: re.Match[str]) -> str:
        nonlocal redactions
        prefix = match.group(1)
        val = match.group(2)
        if prefix.lower().startswith("authorization="):
            if val == "{{CASTERLABS_AUTH}}":
                return match.group(0)
            redactions += 1
            return f"{prefix}{{{{CASTERLABS_AUTH}}}}"
        if val.startswith("{{") and val.endswith("}}"):
            return match.group(0)
        redactions += 1
        return f"{prefix}{{{{REDACTED}}}}"

    new_url = URL_SECRET_PARAM_RE.sub(_repl, url)
    return new_url, redactions


def _resolve_obs_external_path(
    raw_path: str,
    asset_search_dirs: list[Path],
) -> Path | None:
    """Resolve a raw OBS path directly on disk, or by basename inside asset_search_dirs."""
    direct = Path(raw_path)
    if direct.exists():
        return direct
    # Normalize slashes and extract basename for portable test fixtures
    norm = raw_path.replace("\\", "/").rstrip("/")
    basename = norm.split("/")[-1] if "/" in norm else norm
    if not basename:
        return None
    if basename.lower() == "music":
        found_dir = _find_music_dir(asset_search_dirs)
        if found_dir is not None:
            return found_dir
    return _find_file_in_dirs(basename, asset_search_dirs)


def _rewrite_obs_path_value(
    raw_path: str,
    dest_root: Path,
    asset_search_dirs: list[Path],
    dry_run: bool,
    report: MigrationReport,
) -> str:
    """
    Map an external filesystem path found in OBS JSON to `{{ROOT}}/stack/assets/...`,
    copying the referenced file/music folder into `stack/assets/` when available.
    """
    norm = raw_path.replace("\\", "/").rstrip("/")
    basename = norm.split("/")[-1] if "/" in norm else norm
    resolved = _resolve_obs_external_path(raw_path, asset_search_dirs)

    is_music_dir = (
        basename.lower() == "music"
        or (resolved is not None and resolved.is_dir())
    )

    if is_music_dir:
        if resolved is not None and resolved.is_dir():
            copy_music_folder(
                resolved,
                dest_root / "stack" / "assets" / "music",
                dry_run,
                report,
            )
        else:
            report.warnings.append(f"OBS referenced music dir missing on disk: {basename}")
        new_path = "{{ROOT}}/stack/assets/music"
    else:
        if resolved is not None and resolved.is_file():
            copy_file_idempotent(
                resolved,
                dest_root / "stack" / "assets" / basename,
                dry_run,
            )
            rel = f"stack/assets/{basename}"
            if rel not in report.assets_copied:
                report.assets_copied.append(rel)
        else:
            report.warnings.append(
                f"OBS referenced file not found on disk (still rewritten to portable template): {basename}"
            )
        new_path = f"{{{{ROOT}}}}/stack/assets/{basename}"

    report.obs_paths_rewritten.append({"basename": basename, "to": new_path})
    return new_path


def sanitize_obs_scene_data(
    scene_data: dict[str, Any],
    dest_root: Path,
    asset_search_dirs: list[Path],
    dry_run: bool,
    report: MigrationReport,
) -> dict[str, Any]:
    """Deep-sanitize OBS scene collection JSON (New_for_32.json)."""
    # Deep copy via JSON round-trip to avoid mutating caller object
    data = json.loads(json.dumps(scene_data))

    # Drop retired advanced-scene-switcher module (dropped in 2.0; contains unused locks/paths)
    modules = data.get("modules")
    if isinstance(modules, dict) and "advanced-scene-switcher" in modules:
        del modules["advanced-scene-switcher"]

    def _walk(obj: Any, parent_key: str = "") -> Any:
        if isinstance(obj, dict):
            out = {}
            for k, v in obj.items():
                kl = k.lower()
                if isinstance(v, str):
                    if any(w in kl for w in ("password", "secret", "stream_key", "api_key")) and v:
                        if "ws" in kl or "websocket" in kl or "server_password" in kl:
                            out[k] = "{{OBS_WS_PASSWORD}}"
                        else:
                            out[k] = ""
                        report.obs_tokens_redacted += 1
                        continue
                    out[k] = _walk(v, k)
                else:
                    out[k] = _walk(v, k)
            return out
        if isinstance(obj, list):
            return [_walk(item, parent_key) for item in obj]
        if isinstance(obj, str):
            # Ignore USB hardware device IDs (e.g. "Elgato Facecam:\\?\usb#...")
            if HARDWARE_DEVICE_ID_RE.search(obj):
                return obj
            # URLs (Casterlabs widgets, etc.)
            if obj.startswith(("http://", "https://", "ws://", "wss://")):
                sanitized_url, count = _sanitize_url(obj)
                report.obs_tokens_redacted += count
                return sanitized_url
            # External Windows filesystem paths
            if WINDOWS_ABS_PATH_RE.match(obj):
                return _rewrite_obs_path_value(
                    obj, dest_root, asset_search_dirs, dry_run, report
                )
            # Inline absolute paths inside other strings (if any)
            if USER_PATH_LEAK_RE.search(obj):
                report.warnings.append(
                    f"Redacted unexpected user path in OBS key '{parent_key}'"
                )
                return USER_PATH_LEAK_RE.sub("{{ROOT}}/", obj)
            return obj
        return obj

    return _walk(data)


def sanitize_obs_basic_ini(raw_text: str, report: MigrationReport) -> str:
    """
    Sanitize OBS profile `basic.ini`:
      - Drops `[Twitch]`, `[YouTube]`, `[Auth]`, `[OAuth]` sections entirely.
      - Drops any `CookieId`, `Token`, `RefreshToken`, `Password`, `Secret`, `StreamKey` keys.
      - Replaces recording output paths (`FilePath`, `RecFilePath`, `FFFilePath`) and any
        absolute Windows drive path with `{{ROOT}}/runtime/recordings`.
    """
    out_lines: list[str] = []
    skip_section = False

    for line in raw_text.splitlines():
        stripped = line.strip()
        if stripped.startswith("[") and stripped.endswith("]"):
            sec_name = stripped[1:-1].strip().lower()
            skip_section = sec_name in OBS_STRIP_INI_SECTIONS
            if skip_section:
                report.obs_tokens_redacted += 1
                continue
            out_lines.append(line)
            continue

        if skip_section:
            continue

        if "=" in line and not stripped.startswith((";", "#")):
            key, val = line.split("=", 1)
            key_s = key.strip()
            key_l = key_s.lower()

            if any(pat.search(key_s) for pat in OBS_STRIP_INI_KEY_PATTERNS):
                report.obs_tokens_redacted += 1
                continue

            if key_l in OBS_PATH_INI_KEYS or WINDOWS_ABS_PATH_RE.match(val.strip()):
                out_lines.append(f"{key_s}={{{{ROOT}}}}/runtime/recordings")
                report.obs_paths_rewritten.append(
                    {"basename": key_s, "to": "{{ROOT}}/runtime/recordings"}
                )
                continue

            if USER_PATH_LEAK_RE.search(val):
                out_lines.append(f"{key_s}={{{{ROOT}}}}/runtime/recordings")
                report.obs_paths_rewritten.append(
                    {"basename": key_s, "to": "{{ROOT}}/runtime/recordings"}
                )
                continue

        out_lines.append(line)

    # Collapse excessive trailing blank lines
    text = "\n".join(out_lines).rstrip() + "\n"
    return text


def sanitize_obs_websocket_config(raw_data: dict[str, Any], report: MigrationReport) -> dict[str, Any]:
    """Sanitize `plugin_config/obs-websocket/config.json`."""
    data = dict(raw_data)
    if data.get("server_password"):
        data["server_password"] = "{{OBS_WS_PASSWORD}}"
        report.obs_tokens_redacted += 1
    else:
        data["server_password"] = "{{OBS_WS_PASSWORD}}"
    return data


def audit_obs_files(virtual_files: dict[str, str]) -> list[str]:
    """
    Verify ZERO secrets, stream keys, `service.json`, or absolute user/machine paths
    survive in sanitized OBS outputs. Returns list of violation messages (empty = pass).
    """
    findings: list[str] = []

    for rel_path, content in sorted(virtual_files.items()):
        fname = Path(rel_path).name.lower()
        if fname in OBS_EXCLUDED_PROFILE_FILES or fname.startswith("service.json"):
            findings.append(f"Forbidden stream-key file present: {rel_path}")
            continue

        # 1. Absolute user home directory paths (drive-letter Users/ paths)
        if USER_PATH_LEAK_RE.search(content):
            findings.append(f"User home path leaked in {rel_path}")

        # 2. Any Windows drive path outside hardware device IDs (\\?\usb#)
        for line_no, line in enumerate(content.splitlines(), 1):
            if HARDWARE_DEVICE_ID_RE.search(line):
                continue
            for m in ANY_WINDOWS_ABS_PATH_RE.finditer(line):
                matched = m.group(0)
                # Ignore URL schemes like https:// or http:// (those don't match 1-letter drive)
                findings.append(
                    f"Absolute Windows path leaked in {rel_path}:{line_no} ({matched[:40]})"
                )

        # 3. Casterlabs authorization=... must ONLY be {{CASTERLABS_AUTH}}
        for m in CASTERLABS_AUTH_RE.finditer(content):
            val = m.group(2)
            if val != "{{CASTERLABS_AUTH}}":
                findings.append(f"Live Casterlabs authorization token leaked in {rel_path}")

        # 4. OAuth / Twitch / Cookie secrets in INI or JSON
        for pat_name, pat in (
            ("RefreshToken", re.compile(r"(?m)^\s*RefreshToken\s*=", re.IGNORECASE)),
            ("OAuth Token", re.compile(r"(?m)^\s*Token\s*=", re.IGNORECASE)),
            ("CookieId", re.compile(r"(?m)^\s*CookieId\s*=", re.IGNORECASE)),
            ("Twitch section", re.compile(r"(?m)^\s*\[Twitch\]\s*$", re.IGNORECASE)),
            ("Auth section", re.compile(r"(?m)^\s*\[Auth\]\s*$", re.IGNORECASE)),
            ("oauth: token", re.compile(r"oauth:[A-Za-z0-9_]{8,}", re.IGNORECASE)),
        ):
            if pat.search(content):
                findings.append(f"{pat_name} leaked in {rel_path}")

        # 5. obs-websocket password check
        if rel_path.endswith(".json"):
            try:
                parsed = json.loads(content)
            except json.JSONDecodeError as exc:
                findings.append(f"Invalid JSON in {rel_path}: {exc}")
                continue
            if isinstance(parsed, dict):
                pw = parsed.get("server_password")
                if isinstance(pw, str) and pw and pw != "{{OBS_WS_PASSWORD}}":
                    findings.append(f"Live OBS WebSocket server_password leaked in {rel_path}")

    return findings


def sanitize_obs_stack(
    obs_config_dir: Path,
    dest_root: Path,
    asset_search_dirs: list[Path],
    dry_run: bool,
    report: MigrationReport,
) -> dict[str, str]:
    """
    Sanitize OBS scene collection (`New_for_32.json`), `basic/profiles/SPD/`
    (excluding `service.json*` and `*.bak`), and `plugin_config/obs-websocket/config.json`.
    Audits all generated content BEFORE writing to disk.
    """
    virtual_files: dict[str, str] = {}

    if not obs_config_dir.exists():
        report.warnings.append(f"OBS config directory not found: {obs_config_dir}")
        report.audit_passed = True
        return virtual_files

    # 1. Scene collection: basic/scenes/New_for_32.json -> stack/obs/New_for_32.json
    scene_src = obs_config_dir / "basic" / "scenes" / "New_for_32.json"
    if scene_src.exists():
        raw_scene = read_json_file(scene_src)
        sanitized_scene = sanitize_obs_scene_data(
            raw_scene, dest_root, asset_search_dirs, dry_run, report
        )
        virtual_files["stack/obs/New_for_32.json"] = (
            json.dumps(sanitized_scene, indent=4, ensure_ascii=False) + "\n"
        )
    else:
        report.warnings.append(f"OBS scene file not found: {scene_src}")

    # 2. Profile: basic/profiles/SPD/ -> stack/obs/basic/profiles/SPD/
    profile_src = obs_config_dir / "basic" / "profiles" / "SPD"
    if profile_src.is_dir():
        for item in sorted(profile_src.iterdir()):
            if not item.is_file():
                continue
            lname = item.name.lower()
            if lname in OBS_EXCLUDED_PROFILE_FILES or lname.endswith(".bak") or "cookie" in lname:
                report.obs_excluded_files.append(f"basic/profiles/SPD/{item.name}")
                continue
            rel_dst = f"stack/obs/basic/profiles/SPD/{item.name}"
            if lname == "basic.ini":
                raw_ini = item.read_text(encoding="utf-8-sig", errors="replace")
                virtual_files[rel_dst] = sanitize_obs_basic_ini(raw_ini, report)
            elif lname.endswith(".json"):
                parsed = read_json_file(item)
                virtual_files[rel_dst] = json.dumps(parsed, indent=2, ensure_ascii=False) + "\n"
            else:
                virtual_files[rel_dst] = item.read_text(encoding="utf-8-sig", errors="replace")
    else:
        report.warnings.append(f"OBS profile directory not found: {profile_src}")

    # 3. OBS WebSocket config template (if present)
    ws_cfg_src = obs_config_dir / "plugin_config" / "obs-websocket" / "config.json"
    if ws_cfg_src.exists():
        ws_data = read_json_file(ws_cfg_src)
        if isinstance(ws_data, dict):
            sanitized_ws = sanitize_obs_websocket_config(ws_data, report)
            virtual_files["stack/obs/plugin_config/obs-websocket/config.json"] = (
                json.dumps(sanitized_ws, indent=4, ensure_ascii=False) + "\n"
            )

    # 4. Run strict leak audit BEFORE writing any files
    findings = audit_obs_files(virtual_files)
    report.audit_findings = findings
    report.audit_passed = len(findings) == 0
    if findings:
        raise SecretLeakError(
            "OBS sanitization leak audit FAILED:\n  - " + "\n  - ".join(findings)
        )

    # 5. Write sanitized files (unless dry_run)
    for rel_path, content in sorted(virtual_files.items()):
        report.obs_files_written.append(rel_path)
        if not dry_run:
            dst = dest_root / rel_path
            dst.parent.mkdir(parents=True, exist_ok=True)
            dst.write_text(content, encoding="utf-8", newline="\n")

    # 6. Also audit on-disk stack/obs/ if not dry-run (catches stale leaked files)
    if not dry_run:
        obs_dest_dir = dest_root / "stack" / "obs"
        if obs_dest_dir.exists():
            on_disk: dict[str, str] = {}
            for p in sorted(obs_dest_dir.rglob("*")):
                if p.is_file() and p.name != ".gitkeep":
                    rel = p.relative_to(dest_root).as_posix()
                    on_disk[rel] = p.read_text(encoding="utf-8", errors="replace")
            disk_findings = audit_obs_files(on_disk)
            if disk_findings:
                report.audit_passed = False
                report.audit_findings.extend(disk_findings)
                raise SecretLeakError(
                    "On-disk stack/obs/ audit FAILED:\n  - "
                    + "\n  - ".join(disk_findings)
                )

    return virtual_files


# ---------------------------------------------------------------------------
# Hub SQLite Schema & Idempotent Importer (1:1 aligned with hub/app/db.py)
# ---------------------------------------------------------------------------

def _load_hub_db_module(dest_root: Path) -> Any | None:
    """Import `hub.app.db` from dest_root or repo root so schema stays 100% authoritative."""
    import importlib.util

    candidates = [
        dest_root / "hub" / "app" / "db.py",
        Path(__file__).resolve().parents[1] / "hub" / "app" / "db.py",
    ]
    for candidate in candidates:
        if candidate.is_file():
            repo_parent = str(candidate.parents[2])
            if repo_parent not in sys.path:
                sys.path.insert(0, repo_parent)
            try:
                import importlib

                return importlib.import_module("hub.app.db")
            except Exception:
                # Fallback: load SCHEMA_SQL / init_db_sync directly if aiosqlite isn't installed in system Python
                text = candidate.read_text(encoding="utf-8")
                m = re.search(r'SCHEMA_SQL\s*:\s*str\s*=\s*"""(.*?)"""', text, re.DOTALL)
                if m:
                    return {"SCHEMA_SQL": m.group(1)}
    return None


def init_hub_database(db_path: Path, dest_root: Path) -> None:
    """Create and seed the 9-table Hub SQLite database using `hub.app.db.init_db_sync`."""
    db_path.parent.mkdir(parents=True, exist_ok=True)
    mod = _load_hub_db_module(dest_root)
    if mod is not None and hasattr(mod, "init_db_sync"):
        mod.init_db_sync(db_path)
        return

    conn = sqlite3.connect(str(db_path))
    try:
        if isinstance(mod, dict) and mod.get("SCHEMA_SQL"):
            conn.executescript(mod["SCHEMA_SQL"])
        else:
            raise RuntimeError("hub/app/db.py not found; cannot initialize Hub SQLite schema")
        conn.commit()
    finally:
        conn.close()


def migrate_v1_to_sqlite(
    v1_ui: Path,
    db_path: Path,
    dest_root: Path,
    godot_userdata_dir: Path | None,
    dry_run: bool,
    report: MigrationReport,
) -> None:
    """Parse all v1 data files and idempotently import them into `runtime/data/hub.db`."""
    if not v1_ui.exists():
        report.warnings.append(f"v1 UI directory not found: {v1_ui}")
        return

    now_ts = int(time.time())
    viewers = parse_viewer_points(v1_ui / "viewer_points.txt")
    economy_cfg = parse_points_config(v1_ui)
    earnings = parse_monthly_earnings(v1_ui / "monthly_earnings.json")
    bestiary = parse_bestiary_state(v1_ui)
    counters = parse_counters_state(v1_ui)
    profiles = parse_companion_profiles(v1_ui, godot_userdata_dir)
    obs_rules = parse_obs_ui_rules(v1_ui)

    # Include earnings_config inside economy_config per hub/app/db.py contract
    if earnings["meta"]:
        earnings_cfg = {
            "active_month": earnings["meta"].get("active_month", ""),
            "auto_rollover": bool(earnings["meta"].get("auto_rollover", True)),
            "goal_cents": int(earnings["meta"].get("goal_cents", 10000)),
            "pricing": earnings["meta"].get("pricing") or {
                "youtube_membership_cents": 500,
                "twitch_sub_tier1_cents": 500,
                "twitch_sub_tier2_cents": 1000,
                "twitch_sub_tier3_cents": 2500,
                "twitch_sub_prime_cents": 500,
            },
            "tiktok_cents_per_coin": float(earnings["meta"].get("tiktok_cents_per_coin", 0.5)),
        }
        economy_cfg["earnings_config"] = earnings_cfg

    # Enrich viewers with bestiary sprint_xp and session summon counts where usernames match
    sprint_map = bestiary.get("sprint_xp") or {}
    summon_counts_raw = bestiary.get("session_summon_counts") or {}
    summon_counts = {str(k).lower(): int(v or 0) for k, v in summon_counts_raw.items()}
    for v in viewers:
        ukey = v["username_lower"]
        sprint_entry = sprint_map.get(ukey)
        if isinstance(sprint_entry, dict):
            v["sprint_xp"] = int(sprint_entry.get("xp", 0) or 0)
            if sprint_entry.get("display"):
                v["username"] = str(sprint_entry["display"])
        else:
            v["sprint_xp"] = 0
        v["total_summons"] = summon_counts.get(ukey, 0)

    report.db_counts = {
        "viewers": len(viewers),
        "economy_config_keys": len(economy_cfg),
        "active_promos": len(counters.get("free_until") or {}),
        "earnings_events": len(earnings["events"]),
        "bestiary_keys": len(bestiary),
        "companion_profiles": len(profiles),
        "obs_ui_rules_keys": sum(1 for v in obs_rules.values() if v),
        "total_fard": int(counters.get("total_fard", 0)),
        "nine_challenge_deaths": int(counters.get("nine_challenge_deaths", 0)),
        "hero_name_blocklist": len(counters.get("hero_name_blocklist") or []),
    }

    if dry_run:
        return

    init_hub_database(db_path, dest_root)
    conn = sqlite3.connect(str(db_path))
    try:
        # 1. viewers (platform = 'global' for legacy v1 rows; Hub adopts on first activity)
        for v in viewers:
            conn.execute(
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
                    "global",
                    v["username_lower"],
                    v["username"],
                    v["chat_points"],
                    v["donor_points"],
                    v["last_activity_ts"],
                    v["total_summons"],
                    v["sprint_xp"],
                    0,
                    v["role"],
                ),
            )

        # 2. economy_config (includes bestiary_config and earnings_config)
        for k, val in economy_cfg.items():
            conn.execute(
                """
                INSERT INTO economy_config (key, value_json, updated_ts)
                VALUES (?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET
                    value_json = excluded.value_json,
                    updated_ts = excluded.updated_ts
                """,
                (str(k), json.dumps(val, ensure_ascii=False), now_ts),
            )

        # 3. active_promos (_global_settings + timed free promos)
        promo_globals = {
            "double_points_until_ts": int(counters.get("double_points_end_ts", 0) or 0),
            "spend_enabled": bool(counters.get("spend_enabled", True)),
            "default_free_minutes": int(counters.get("default_free_minutes", 5) or 5),
        }
        conn.execute(
            """
            INSERT INTO active_promos (cost_key, free_until_ts, meta_json, updated_ts)
            VALUES ('_global_settings', 0, ?, ?)
            ON CONFLICT(cost_key) DO UPDATE SET
                meta_json = excluded.meta_json,
                updated_ts = excluded.updated_ts
            """,
            (json.dumps(promo_globals, ensure_ascii=False), now_ts),
        )
        for cost_key, end_ts in (counters.get("free_until") or {}).items():
            try:
                end_int = int(float(end_ts))
            except (TypeError, ValueError):
                continue
            conn.execute(
                """
                INSERT INTO active_promos (cost_key, free_until_ts, meta_json, updated_ts)
                VALUES (?, ?, '{}', ?)
                ON CONFLICT(cost_key) DO UPDATE SET
                    free_until_ts = excluded.free_until_ts,
                    updated_ts = excluded.updated_ts
                """,
                (str(cost_key), end_int, now_ts),
            )

        # 4. earnings_events (deterministic event_id for idempotent INSERT OR IGNORE)
        month_idx_counter: dict[str, int] = {}
        for ev in earnings["events"]:
            mk = ev["month_key"]
            idx = month_idx_counter.get(mk, 0)
            month_idx_counter[mk] = idx + 1
            is_reconcile = ev["meta_json"].get("source") == "v1_balance_reconcile"
            event_id = f"v1:{mk}:reconcile" if is_reconcile else f"v1:{mk}:{idx}"
            conn.execute(
                """
                INSERT OR IGNORE INTO earnings_events (
                    event_id, month_key, platform, kind, donor_name,
                    amount_cents, meta_json, created_ts
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    event_id,
                    mk,
                    ev["platform"],
                    ev["kind"],
                    ev["donor_name"],
                    ev["amount_cents"],
                    json.dumps(ev["meta_json"], ensure_ascii=False),
                    ev["created_ts"],
                ),
            )

        # 5. bestiary_state (key = 'current' + 'summon_events')
        if bestiary:
            canonical_bestiary = {
                "level": int(bestiary.get("level", 1) or 1),
                "bar_xp": int(bestiary.get("bar_xp", 0) or 0),
                "sprint_xp": bestiary.get("sprint_xp") or {},
                "heat_events": bestiary.get("heat_events") or [],
                "hall_of_fame": bestiary.get("hall_of_fame") or [],
                "sprint_winners": bestiary.get("sprint_winners") or [],
                "last_level_up_ts": int(bestiary.get("last_level_up_ts", 0) or 0),
                "session_summon_counts": bestiary.get("session_summon_counts") or {},
                "last_monster_by_user": bestiary.get("last_monster_by_user") or {},
                "shatter_claimed_pips": bestiary.get("shatter_claimed_pips") or [],
                "last_shatter_seq": int(bestiary.get("last_shatter_seq", 0) or 0),
                "last_shatter_ts": int(bestiary.get("last_shatter_ts", 0) or 0),
                "bar_contrib": bestiary.get("bar_contrib") or {},
                "last_crown_reason": str(bestiary.get("last_crown_reason") or ""),
                "last_crown_donor": int(bestiary.get("last_crown_donor", 0) or 0),
            }
            conn.execute(
                """
                INSERT INTO bestiary_state (key, value_json, updated_ts)
                VALUES ('current', ?, ?)
                ON CONFLICT(key) DO UPDATE SET
                    value_json = excluded.value_json,
                    updated_ts = excluded.updated_ts
                """,
                (json.dumps(canonical_bestiary, ensure_ascii=False), now_ts),
            )
            conn.execute(
                "INSERT OR IGNORE INTO bestiary_state (key, value_json, updated_ts) VALUES ('summon_events', '[]', ?)",
                (now_ts,),
            )

        # 6. companion_profiles
        if profiles:
            conn.execute("UPDATE companion_profiles SET is_active = 0")
            for p in profiles:
                conn.execute(
                    """
                    INSERT INTO companion_profiles (
                        profile_name, is_active, revision, settings_json, updated_ts
                    ) VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT(profile_name) DO UPDATE SET
                        is_active = excluded.is_active,
                        revision = excluded.revision,
                        settings_json = excluded.settings_json,
                        updated_ts = excluded.updated_ts
                    """,
                    (
                        p["profile_name"],
                        1 if p["is_active"] else 0,
                        int(p.get("revision", 1) or 1),
                        json.dumps(p["settings"], ensure_ascii=False),
                        int(p["updated_ts"]),
                    ),
                )

        # 7. obs_ui_rules (column: config_json)
        for rk in ("inv_layout", "ui_actions"):
            rv = obs_rules.get(rk)
            if rv:
                conn.execute(
                    """
                    INSERT INTO obs_ui_rules (rule_key, config_json, updated_ts)
                    VALUES (?, ?, ?)
                    ON CONFLICT(rule_key) DO UPDATE SET
                        config_json = excluded.config_json,
                        updated_ts = excluded.updated_ts
                    """,
                    (rk, json.dumps(rv, ensure_ascii=False), now_ts),
                )

        # 8. counters_state (exact keys expected by Hub)
        session_default = {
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
        }
        session_merged = {**session_default, **(counters.get("session_state") or {})}
        counter_entries = {
            "total_fard": int(counters["total_fard"]),
            "nine_challenge_deaths": int(counters["nine_challenge_deaths"]),
            "streamer_chat_score": counters["streamer_chat_score"],
            "hero_name_state": counters["hero_name_state"],
            "session_state": session_merged,
        }
        for ck, cv in counter_entries.items():
            conn.execute(
                """
                INSERT INTO counters_state (key, value_json, updated_ts)
                VALUES (?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET
                    value_json = excluded.value_json,
                    updated_ts = excluded.updated_ts
                """,
                (ck, json.dumps(cv, ensure_ascii=False), now_ts),
            )

        conn.commit()
    finally:
        conn.close()


# ---------------------------------------------------------------------------
# Main Orchestrator & CLI
# ---------------------------------------------------------------------------

def run_migration(
    *,
    v1_root: Path,
    obs_config_dir: Path,
    dest_root: Path,
    db_path: Path | None = None,
    asset_search_dirs: list[Path] | None = None,
    sounds_sources: list[Path] | None = None,
    godot_userdata_dir: Path | None = None,
    dry_run: bool = False,
    skip_db: bool = False,
    skip_assets: bool = False,
    skip_obs: bool = False,
) -> MigrationReport:
    resolved_db = db_path or (dest_root / "runtime" / "data" / "hub.db")
    resolved_assets = asset_search_dirs if asset_search_dirs is not None else default_asset_search_dirs()
    resolved_sounds = sounds_sources if sounds_sources is not None else default_sounds_sources()

    report = MigrationReport(
        dry_run=dry_run,
        v1_root=str(v1_root),
        obs_config_dir=str(obs_config_dir),
        dest_root=str(dest_root),
        db_path=str(resolved_db),
    )

    v1_ui = v1_root / "Lastest UI" if (v1_root / "Lastest UI").is_dir() else v1_root

    if not skip_assets:
        copy_external_assets_and_sounds(
            dest_root=dest_root,
            asset_search_dirs=resolved_assets,
            sounds_sources=resolved_sounds,
            dry_run=dry_run,
            report=report,
        )

    if not skip_obs:
        sanitize_obs_stack(
            obs_config_dir=obs_config_dir,
            dest_root=dest_root,
            asset_search_dirs=resolved_assets,
            dry_run=dry_run,
            report=report,
        )
    else:
        report.audit_passed = True

    if not skip_db:
        migrate_v1_to_sqlite(
            v1_ui=v1_ui,
            db_path=resolved_db,
            dest_root=dest_root,
            godot_userdata_dir=godot_userdata_dir,
            dry_run=dry_run,
            report=report,
        )

    return report


def build_arg_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="One-time v1 -> 2.0 migrator (SQLite DB + assets + OBS sanitization)."
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Analyze and audit everything without writing any files.",
    )
    parser.add_argument(
        "--dest-root",
        type=Path,
        default=None,
        help="Destination 2.0 repo root (default: parent of scripts/).",
    )
    parser.add_argument(
        "--v1-root",
        type=Path,
        default=None,
        help="Read-only v1 repo root (or Lastest UI folder).",
    )
    parser.add_argument(
        "--obs-config-dir",
        type=Path,
        default=None,
        help="Read-only OBS Studio config/obs-studio directory.",
    )
    parser.add_argument(
        "--db-path",
        type=Path,
        default=None,
        help="Target Hub SQLite database path (default: <dest-root>/runtime/data/hub.db).",
    )
    parser.add_argument(
        "--assets-root",
        type=Path,
        action="append",
        default=None,
        help="Additional/override external asset directory (repeatable).",
    )
    parser.add_argument(
        "--sounds-sources",
        type=Path,
        action="append",
        default=None,
        help="Additional/override external sound directory (repeatable).",
    )
    parser.add_argument(
        "--godot-userdata-dir",
        type=Path,
        default=None,
        help="Optional Godot app_userdata/SPD Companion 3 directory for audio/local profiles.",
    )
    parser.add_argument("--skip-db", action="store_true", help="Skip SQLite DB migration.")
    parser.add_argument("--skip-assets", action="store_true", help="Skip external asset/sound copying.")
    parser.add_argument("--skip-obs", action="store_true", help="Skip OBS sanitization.")
    parser.add_argument("--json", action="store_true", help="Print full report as JSON.")
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_arg_parser()
    args = parser.parse_args(argv)

    dest_root = (args.dest_root or default_dest_root()).resolve()
    v1_root = (args.v1_root or default_v1_root(dest_root)).resolve()
    obs_config_dir = (args.obs_config_dir or default_obs_config_dir()).resolve()
    asset_dirs = [p.resolve() for p in args.assets_root] if args.assets_root else None
    sound_dirs = [p.resolve() for p in args.sounds_sources] if args.sounds_sources else None
    godot_dir = (
        args.godot_userdata_dir.resolve()
        if args.godot_userdata_dir
        else default_godot_userdata_dir()
    )

    try:
        report = run_migration(
            v1_root=v1_root,
            obs_config_dir=obs_config_dir,
            dest_root=dest_root,
            db_path=args.db_path.resolve() if args.db_path else None,
            asset_search_dirs=asset_dirs,
            sounds_sources=sound_dirs,
            godot_userdata_dir=godot_dir,
            dry_run=args.dry_run,
            skip_db=args.skip_db,
            skip_assets=args.skip_assets,
            skip_obs=args.skip_obs,
        )
    except SecretLeakError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2

    if args.json:
        print(json.dumps(report.to_dict(), indent=2))
    else:
        mode = "DRY-RUN" if report.dry_run else "LIVE"
        print(f"=== SPD Stream Ecosystem 2.0 Migration ({mode}) ===")
        print(f"DB counts        : {json.dumps(report.db_counts)}")
        print(f"Assets copied    : {len(report.assets_copied)} ({', '.join(report.assets_copied)})")
        print(f"Music tracks     : {len(report.music_copied)}")
        print(f"Sounds copied    : {len(report.sounds_copied)} ({', '.join(report.sounds_copied)})")
        print(f"OBS files        : {len(report.obs_files_written)} ({', '.join(report.obs_files_written)})")
        print(f"OBS paths fixed  : {len(report.obs_paths_rewritten)}")
        print(f"OBS secrets strip: {report.obs_tokens_redacted}")
        print(f"OBS excluded     : {', '.join(report.obs_excluded_files) or 'none'}")
        print(f"OBS leak audit   : {'PASS (0 leaks)' if report.audit_passed else 'FAIL'}")
        if report.warnings:
            print("Warnings:")
            for w in report.warnings:
                print(f"  - {w}")

    return 0 if report.audit_passed else 2


if __name__ == "__main__":
    raise SystemExit(main())
