"""SQLite companion_profiles single source of truth for Godot F2 <-> /points-config sync."""
from __future__ import annotations

import copy
from typing import Any, Awaitable, Callable, Optional

from hub.app.db import DEFAULT_COMPANION_SETTINGS, HubDatabase


def _deep_merge(base: dict[str, Any], patch: dict[str, Any]) -> dict[str, Any]:
    """Recursively merge dict patch into a deep copy of base."""
    out = copy.deepcopy(base)
    for k, v in patch.items():
        if isinstance(v, dict) and isinstance(out.get(k), dict):
            out[k] = _deep_merge(out[k], v)
        else:
            out[k] = copy.deepcopy(v)
    return out


def _strip_forbidden_secret_fields(settings: dict[str, Any]) -> dict[str, Any]:
    """Ensure legacy API tokens/passwords are never persisted inside Companion settings."""
    cleaned = copy.deepcopy(settings) if isinstance(settings, dict) else {}
    forbidden_keys = {
        "obs_ws_password",
        "obs_password",
        "twitch_client_id",
        "twitch_client_secret",
        "twitch_oauth_token",
        "youtube_api_key",
        "casterlabs_auth",
        "casterlabs_widget_url",
        "play_along_token",
    }
    for section_key in list(cleaned.keys()):
        if section_key.lower() in forbidden_keys:
            cleaned.pop(section_key, None)
            continue
        sec = cleaned.get(section_key)
        if isinstance(sec, dict):
            for k in list(sec.keys()):
                if k.lower() in forbidden_keys:
                    sec.pop(k, None)
    return cleaned


class SettingsStore:
    """Manages Companion settings & profiles with revision tracking and live broadcast."""

    def __init__(
        self,
        db: HubDatabase,
        *,
        on_settings_sync: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self.db = db
        self._on_settings_sync = on_settings_sync

    async def get_state(self) -> dict[str, Any]:
        active = await self.db.get_active_profile()
        profiles = await self.db.list_profiles()
        return {
            "active_profile": active["profile_name"],
            "profiles": [p["profile_name"] for p in profiles],
            "settings_revision": int(active["revision"]),
            "settings": _deep_merge(DEFAULT_COMPANION_SETTINGS, active["settings"] or {}),
        }

    async def list_profiles(self) -> list[dict[str, Any]]:
        return await self.db.list_profiles()

    async def update_settings(
        self,
        *,
        settings: dict[str, Any],
        profile_name: Optional[str] = None,
        source: str = "hub",
        merge: bool = True,
        base_revision: Optional[int] = None,
    ) -> dict[str, Any]:
        """Update settings for target (or active) profile, bump revision, and broadcast settings_sync."""
        active = await self.db.get_active_profile()
        target_name = (profile_name or active["profile_name"]).strip() or active["profile_name"]
        existing = await self.db.get_profile(target_name)
        current_settings = (
            existing["settings"] if existing else copy.deepcopy(DEFAULT_COMPANION_SETTINGS)
        )
        sanitized_patch = _strip_forbidden_secret_fields(settings)
        final_settings = (
            _deep_merge(current_settings, sanitized_patch) if merge else sanitized_patch
        )
        saved = await self.db.save_profile(
            target_name,
            final_settings,
            activate=(target_name == active["profile_name"] or existing is None),
        )
        profiles = [p["profile_name"] for p in await self.db.list_profiles()]
        sync_payload = {
            "profile_name": saved["profile_name"],
            "profiles": profiles,
            "revision": int(saved["revision"]),
            "source": source,
            "settings": _deep_merge(DEFAULT_COMPANION_SETTINGS, saved["settings"]),
        }
        if self._on_settings_sync is not None:
            await self._on_settings_sync(sync_payload)
        return sync_payload

    async def select_profile(self, profile_name: str, *, source: str = "hub") -> Optional[dict[str, Any]]:
        selected = await self.db.select_profile(profile_name)
        if selected is None:
            return None
        profiles = [p["profile_name"] for p in await self.db.list_profiles()]
        sync_payload = {
            "profile_name": selected["profile_name"],
            "profiles": profiles,
            "revision": int(selected["revision"]),
            "source": source,
            "settings": _deep_merge(DEFAULT_COMPANION_SETTINGS, selected["settings"]),
        }
        if self._on_settings_sync is not None:
            await self._on_settings_sync(sync_payload)
        return sync_payload

    async def save_profile(
        self,
        profile_name: str,
        settings: Optional[dict[str, Any]] = None,
        *,
        activate: bool = True,
        source: str = "hub",
    ) -> dict[str, Any]:
        name = profile_name.strip()
        if not name:
            raise ValueError("profile_name cannot be empty")
        if settings is None:
            active = await self.db.get_active_profile()
            payload_settings = copy.deepcopy(active["settings"])
        else:
            payload_settings = _strip_forbidden_secret_fields(settings)
        saved = await self.db.save_profile(name, payload_settings, activate=activate)
        profiles = [p["profile_name"] for p in await self.db.list_profiles()]
        sync_payload = {
            "profile_name": saved["profile_name"],
            "profiles": profiles,
            "revision": int(saved["revision"]),
            "source": source,
            "settings": _deep_merge(DEFAULT_COMPANION_SETTINGS, saved["settings"]),
        }
        if self._on_settings_sync is not None:
            await self._on_settings_sync(sync_payload)
        return sync_payload

    async def delete_profile(self, profile_name: str, *, source: str = "hub") -> tuple[bool, Optional[dict[str, Any]]]:
        deleted = await self.db.delete_profile(profile_name)
        if not deleted:
            return False, None
        active = await self.db.get_active_profile()
        profiles = [p["profile_name"] for p in await self.db.list_profiles()]
        sync_payload = {
            "profile_name": active["profile_name"],
            "profiles": profiles,
            "revision": int(active["revision"]),
            "source": source,
            "settings": _deep_merge(DEFAULT_COMPANION_SETTINGS, active["settings"]),
        }
        if self._on_settings_sync is not None:
            await self._on_settings_sync(sync_payload)
        return True, sync_payload
