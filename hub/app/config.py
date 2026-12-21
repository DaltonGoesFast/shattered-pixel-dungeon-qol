"""Hub configuration & secrets loader (relative to repo root, zero hardcoded user paths)."""
from __future__ import annotations

import json
import os
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

REPO_ROOT: Path = Path(__file__).resolve().parents[2]
HUB_ROOT: Path = REPO_ROOT / "hub"
WEB_ROOT: Path = HUB_ROOT / "web"

DEFAULT_CONFIG: dict[str, Any] = {
    "host": "127.0.0.1",
    "port": 5000,
    "game_ws_url": "ws://127.0.0.1:5001",
    "obs_ws_url": "ws://127.0.0.1:4455",
    "tiktok_cents_per_coin": 0.5,
    "tiktok_poll_interval_sec": 30.0,
    "game_command_timeout_sec": 5.0,
    "viewer_poll_interval_sec": 30.0,
    "youtube_search_interval_sec": 300.0,
    "enable_outbound_bridges": True,
    "bot_username": "daltongoesslow",
    "commands_doc_url": "https://github.com/DaltonGoesFast/shattered-pixel-dungeon-qol/blob/master/COMMANDS.md",
}


def resolve_data_dir(override: str | Path | None = None) -> Path:
    """Resolve runtime data directory relative to repo root (or explicit override / env)."""
    if override is not None:
        return Path(override).resolve()
    env_dir = os.environ.get("HUB_DATA_DIR", "").strip()
    if env_dir:
        return Path(env_dir).resolve()
    return REPO_ROOT / "runtime" / "data"


def parse_env_file(path: Path) -> dict[str, str]:
    """Parse a simple KEY=VALUE .env file without mutating os.environ."""
    result: dict[str, str] = {}
    if not path.is_file():
        return result
    try:
        raw_lines = path.read_text(encoding="utf-8-sig").splitlines()
    except OSError:
        return result
    for line in raw_lines:
        stripped = line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        if stripped.startswith("export "):
            stripped = stripped[7:].strip()
        if "=" not in stripped:
            continue
        key, val = stripped.split("=", 1)
        key = key.strip()
        val = val.strip()
        if not key:
            continue
        if len(val) >= 2 and val[0] == val[-1] and val[0] in ('"', "'"):
            val = val[1:-1]
        result[key] = val
    return result


@dataclass
class HubSettings:
    """Resolved runtime configuration and secrets for the Stream Hub."""

    data_dir: Path
    db_path: Path
    config_path: Path
    secrets_path: Path
    host: str = "127.0.0.1"
    port: int = 5000
    game_ws_url: str = "ws://127.0.0.1:5001"
    obs_ws_url: str = "ws://127.0.0.1:4455"
    tiktok_cents_per_coin: float = 0.5
    tiktok_poll_interval_sec: float = 30.0
    game_command_timeout_sec: float = 5.0
    viewer_poll_interval_sec: float = 30.0
    youtube_search_interval_sec: float = 300.0
    enable_outbound_bridges: bool = True
    bot_username: str = "daltongoesslow"
    commands_doc_url: str = DEFAULT_CONFIG["commands_doc_url"]
    secrets: dict[str, str] = field(default_factory=dict, repr=False)

    @property
    def obs_ws_password(self) -> str:
        return self.secrets.get("OBS_WS_PASSWORD", "").strip()

    @property
    def tiktok_username(self) -> str:
        return self.secrets.get("TIKTOK_USERNAME", "").strip().lstrip("@").strip()

    @property
    def eulerstream_api_key(self) -> str:
        return self.secrets.get("EULERSTREAM_API_KEY", "").strip()

    @property
    def twitch_client_id(self) -> str:
        return self.secrets.get("TWITCH_CLIENT_ID", "").strip()

    @property
    def twitch_client_secret(self) -> str:
        return self.secrets.get("TWITCH_CLIENT_SECRET", "").strip()

    @property
    def twitch_channel(self) -> str:
        return self.secrets.get("TWITCH_CHANNEL", "").strip()

    @property
    def youtube_api_key(self) -> str:
        return self.secrets.get("YOUTUBE_API_KEY", "").strip()

    @property
    def youtube_channel_id(self) -> str:
        return self.secrets.get("YOUTUBE_CHANNEL_ID", "").strip()

    @property
    def play_along_token(self) -> str:
        return self.secrets.get("PLAY_ALONG_TOKEN", "").strip()


def load_settings(
    data_dir: str | Path | None = None,
    *,
    db_path: str | Path | None = None,
    enable_outbound_bridges: bool | None = None,
) -> HubSettings:
    """Load runtime/data/config.json and runtime/data/secrets.env cleanly."""
    resolved_dir = resolve_data_dir(data_dir)
    resolved_dir.mkdir(parents=True, exist_ok=True)
    config_path = resolved_dir / "config.json"
    secrets_path = resolved_dir / "secrets.env"
    resolved_db = Path(db_path).resolve() if db_path is not None else (resolved_dir / "hub.db")

    cfg = dict(DEFAULT_CONFIG)
    if config_path.is_file():
        try:
            raw = json.loads(config_path.read_text(encoding="utf-8"))
            if isinstance(raw, dict):
                cfg.update(raw)
        except (json.JSONDecodeError, OSError):
            pass

    secrets = parse_env_file(secrets_path)
    # Allow explicit environment overrides for container/CI/testing without writing files
    for key in (
        "OBS_WS_PASSWORD",
        "TIKTOK_USERNAME",
        "EULERSTREAM_API_KEY",
        "TWITCH_CLIENT_ID",
        "TWITCH_CLIENT_SECRET",
        "TWITCH_CHANNEL",
        "YOUTUBE_API_KEY",
        "YOUTUBE_CHANNEL_ID",
        "PLAY_ALONG_TOKEN",
    ):
        env_val = os.environ.get(key)
        if env_val is not None and env_val.strip() != "":
            secrets[key] = env_val.strip()

    bridges_enabled = (
        bool(enable_outbound_bridges)
        if enable_outbound_bridges is not None
        else bool(cfg.get("enable_outbound_bridges", True))
    )
    if os.environ.get("HUB_DISABLE_BRIDGES", "").strip().lower() in ("1", "true", "yes"):
        bridges_enabled = False

    return HubSettings(
        data_dir=resolved_dir,
        db_path=resolved_db,
        config_path=config_path,
        secrets_path=secrets_path,
        host=str(cfg.get("host", "127.0.0.1")),
        port=int(cfg.get("port", 5000)),
        game_ws_url=str(cfg.get("game_ws_url", "ws://127.0.0.1:5001")),
        obs_ws_url=str(cfg.get("obs_ws_url", "ws://127.0.0.1:4455")),
        tiktok_cents_per_coin=float(cfg.get("tiktok_cents_per_coin", 0.5)),
        tiktok_poll_interval_sec=float(cfg.get("tiktok_poll_interval_sec", 30.0)),
        game_command_timeout_sec=float(cfg.get("game_command_timeout_sec", 5.0)),
        viewer_poll_interval_sec=float(cfg.get("viewer_poll_interval_sec", 30.0)),
        youtube_search_interval_sec=float(cfg.get("youtube_search_interval_sec", 300.0)),
        enable_outbound_bridges=bridges_enabled,
        bot_username=str(cfg.get("bot_username", "daltongoesslow")).strip().lower(),
        commands_doc_url=str(cfg.get("commands_doc_url", DEFAULT_CONFIG["commands_doc_url"])),
        secrets=secrets,
    )
