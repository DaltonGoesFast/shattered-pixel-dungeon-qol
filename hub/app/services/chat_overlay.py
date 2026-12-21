"""Unified Chat Overlay service: config persistence, crowns, YT emotes/badges, and /ws/chat fan-out."""
from __future__ import annotations

import collections
import copy
import re
import time
import uuid
from pathlib import Path
from typing import Any, Optional

from fastapi import WebSocket

from hub.app.config import WEB_ROOT
from hub.app.db import HubDatabase
from hub.app.services.bestiary import BestiaryService
from hub.app.services.economy import parse_chat_command

CONFIG_KEY = "chat_overlay_config"
YT_MEMBER_MONTHS_KEY = "youtube_member_months"
HISTORY_MAX_LEN = 40

IMAGE_EXTS: frozenset[str] = frozenset({".png", ".gif", ".webp"})
_COLON_EMOTE_RE = re.compile(r":([A-Za-z0-9_]+):")

DEFAULT_CHAT_OVERLAY_CONFIG: dict[str, Any] = {
    "shared": {
        "font_family": "SPD Pixel",
        "custom_font_family": "",
        "text_color": "#f4f6fb",
        "line_height": 1.35,
        "message_gap_px": 6,
        "message_bg_color": "#0d1117",
        "message_radius_px": 6,
        "animation": "slide",
        "text_outline_mode": "thin",
        "text_outline_color": "#000000",
        "drop_shadow_mode": "pixel",
        "drop_shadow_color": "#000000",
        "show_platform_icons": True,
        "platform_icon_color_mode": "brand",
        "username_color_mode": "user",
        "custom_username_color": "#f2b749",
        "platform_colors": {"twitch": "#9146ff", "youtube": "#ff4e45", "tiktok": "#fe2c55"},
        "use_role_colors": False,
        "broadcaster_color": "#f2b749",
        "mod_color": "#34d399",
        "sub_color": "#60a5fa",
        "show_role_badges": True,
        "show_crowns": True,
        "show_emotes": True,
        "yt_emote_prefix": "",
        "commands_mode": "whitelist",
        "command_whitelist": [],
        "bot_replies_mode": "whitelist",
        "reply_whitelist": [],
        "show_donations": True,
        "show_follows": True,
        "show_first_words": True,
        "custom_css": "",
    },
    "slots": {
        "main": {
            "fade_sec": 0,
            "font_size_px": 16,
            "max_messages": 30,
            "align": "left",
            "direction": "bottom-up",
            "message_bg_opacity": 0.0,
            "platforms": {"twitch": True, "youtube": True, "tiktok": True},
        },
        "vertical": {
            "fade_sec": 20,
            "font_size_px": 18,
            "max_messages": 12,
            "align": "left",
            "direction": "bottom-up",
            "message_bg_opacity": 0.0,
            "platforms": {"twitch": True, "youtube": True, "tiktok": True},
        },
    },
}

_RANK_CROWN_MAP: dict[int, str] = {1: "gold", 2: "silver", 3: "bronze"}

_MEMBER_BADGE_TIERS: tuple[tuple[int, str], ...] = (
    (12, "member_12m_plate.png"),
    (6, "member_6m_scale.png"),
    (2, "member_2m_chain.png"),
    (1, "member_1m_leather.png"),
    (0, "member_0m_cloth.png"),
)


def _deep_merge(base: dict[str, Any], patch: dict[str, Any]) -> dict[str, Any]:
    out = copy.deepcopy(base)
    for k, v in patch.items():
        if isinstance(v, dict) and isinstance(out.get(k), dict):
            out[k] = _deep_merge(out[k], v)
        else:
            out[k] = copy.deepcopy(v)
    return out


def _normalize_cmd_name(raw: Any) -> str:
    return str(raw or "").strip().lower().lstrip("!")


def normalize_command_list(raw: Any) -> list[str]:
    if raw is None:
        return []
    if isinstance(raw, str):
        tokens = re.split(r"[,\s]+", raw)
    elif isinstance(raw, (list, tuple, set)):
        tokens = [str(item) for item in raw]
    else:
        return []
    seen: set[str] = set()
    out: list[str] = []
    for tok in tokens:
        norm = _normalize_cmd_name(tok)
        if norm and norm not in seen:
            seen.add(norm)
            out.append(norm)
    return out


def _normalize_config(cfg: dict[str, Any]) -> dict[str, Any]:
    merged = _deep_merge(DEFAULT_CHAT_OVERLAY_CONFIG, cfg if isinstance(cfg, dict) else {})
    shared = merged["shared"]
    shared["command_whitelist"] = normalize_command_list(shared.get("command_whitelist"))
    shared["reply_whitelist"] = normalize_command_list(shared.get("reply_whitelist"))
    shared["yt_emote_prefix"] = str(shared.get("yt_emote_prefix") or "").strip()

    for slot_name in ("main", "vertical"):
        slot = merged["slots"][slot_name]
        try:
            slot["fade_sec"] = max(0, int(slot.get("fade_sec", 0) or 0))
        except (TypeError, ValueError):
            slot["fade_sec"] = 0
        try:
            slot["font_size_px"] = max(8, int(slot.get("font_size_px", 16) or 16))
        except (TypeError, ValueError):
            slot["font_size_px"] = 16
        try:
            slot["max_messages"] = max(1, int(slot.get("max_messages", 20) or 20))
        except (TypeError, ValueError):
            slot["max_messages"] = 20
        try:
            slot["message_bg_opacity"] = max(0.0, min(1.0, float(slot.get("message_bg_opacity", 0.0) or 0.0)))
        except (TypeError, ValueError):
            slot["message_bg_opacity"] = 0.0
    return merged


def scan_yt_emotes(web_root: Path = WEB_ROOT) -> list[dict[str, str]]:
    folder = web_root / "assets" / "yt_emotes"
    if not folder.is_dir():
        return []
    files = sorted(
        (p for p in folder.iterdir() if p.is_file() and p.suffix.lower() in IMAGE_EXTS),
        key=lambda p: p.stem.lower(),
    )
    return [{"name": p.stem, "url": f"/static/assets/yt_emotes/{p.name}"} for p in files]


def scan_yt_badges(web_root: Path = WEB_ROOT) -> list[dict[str, str]]:
    folder = web_root / "assets" / "yt_badges"
    if not folder.is_dir():
        return []
    files = sorted(
        (p for p in folder.iterdir() if p.is_file() and p.suffix.lower() in IMAGE_EXTS),
        key=lambda p: p.name.lower(),
    )
    return [{"name": p.stem, "url": f"/static/assets/yt_badges/{p.name}"} for p in files]


def resolve_member_badge_url(months: int, yt_badges: Optional[list[dict[str, str]]] = None) -> str:
    m = max(0, int(months or 0))
    chosen = "member_0m_cloth.png"
    for threshold, fname in _MEMBER_BADGE_TIERS:
        if m >= threshold:
            chosen = fname
            break
    if yt_badges is not None:
        target_url = f"/static/assets/yt_badges/{chosen}"
        for b in yt_badges:
            if b.get("url") == target_url:
                return target_url
        if not yt_badges:
            return ""
    return f"/static/assets/yt_badges/{chosen}"


def _normalize_media_url(raw: Any) -> str:
    url = str(raw or "").strip()
    if not url:
        return ""
    if url.startswith("//"):
        return f"https:{url}"
    if url.lower().startswith("http://"):
        return "https://" + url[7:]
    return url


def _normalize_emotes(raw: Any) -> list[dict[str, Any]]:
    if not isinstance(raw, list):
        return []
    out: list[dict[str, Any]] = []
    for entry in raw:
        if not isinstance(entry, dict):
            continue
        url = _normalize_media_url(entry.get("url"))
        if not url:
            continue
        try:
            raw_start = entry.get("start")
            raw_end = entry.get("end")
            start = -1 if raw_start is None else int(raw_start)
            end = -1 if raw_end is None else int(raw_end)
        except (TypeError, ValueError):
            start, end = -1, -1
        out.append({
            "name": str(entry.get("name") or ""),
            "url": url,
            "start": start,
            "end": end,
        })
    return out


def _normalize_badges(raw: Any) -> list[dict[str, str]]:
    if not isinstance(raw, list):
        return []
    out: list[dict[str, str]] = []
    for entry in raw:
        if not isinstance(entry, dict):
            continue
        url = _normalize_media_url(entry.get("url"))
        if not url:
            continue
        out.append({
            "name": str(entry.get("name") or ""),
            "url": url,
        })
    return out


class ChatOverlayService:
    """Manages unified chat overlay state, assets, crowns, history, and /ws/chat connections."""

    def __init__(
        self,
        db: HubDatabase,
        bestiary: BestiaryService,
        *,
        bot_username: str = "daltongoesslow",
        web_root: Optional[Path] = None,
    ):
        self.db = db
        self.bestiary = bestiary
        self.bot_username = bot_username.strip().lower()
        self.web_root = web_root or WEB_ROOT
        self.yt_emotes: list[dict[str, str]] = scan_yt_emotes(self.web_root)
        self.yt_badges: list[dict[str, str]] = scan_yt_badges(self.web_root)
        self._emote_map: dict[str, dict[str, str]] = {
            e["name"].lower(): e for e in self.yt_emotes
        }
        self._crowns: dict[str, list[str]] = {}
        self._history: collections.deque[dict[str, Any]] = collections.deque(maxlen=HISTORY_MAX_LEN)
        self._clients: set[WebSocket] = set()

    def refresh_assets(self) -> None:
        self.yt_emotes = scan_yt_emotes(self.web_root)
        self.yt_badges = scan_yt_badges(self.web_root)
        self._emote_map = {e["name"].lower(): e for e in self.yt_emotes}

    @staticmethod
    def get_urls(host: str = "127.0.0.1", port: int = 5000) -> dict[str, str]:
        base = f"http://{host}:{port}/chat-overlay"
        return {
            "main": f"{base}?slot=main",
            "vertical": f"{base}?slot=vertical",
        }

    # ------------------------------------------------------------------
    # Config persistence
    # ------------------------------------------------------------------

    async def get_config(self) -> dict[str, Any]:
        raw = await self.db.get_economy_value(CONFIG_KEY, DEFAULT_CHAT_OVERLAY_CONFIG)
        return _normalize_config(raw if isinstance(raw, dict) else {})

    async def update_config(self, patch: dict[str, Any]) -> dict[str, Any]:
        current = await self.get_config()
        merged = _normalize_config(_deep_merge(current, patch if isinstance(patch, dict) else {}))
        await self.db.set_economy_value(CONFIG_KEY, merged)
        await self._broadcast({"type": "config_sync", "config": merged})
        return merged

    async def reset_config(self) -> dict[str, Any]:
        defaults = _normalize_config(copy.deepcopy(DEFAULT_CHAT_OVERLAY_CONFIG))
        await self.db.set_economy_value(CONFIG_KEY, defaults)
        await self._broadcast({"type": "config_sync", "config": defaults})
        return defaults

    # ------------------------------------------------------------------
    # Bestiary crowns
    # ------------------------------------------------------------------

    def get_crowns(self) -> dict[str, list[str]]:
        return {k: list(v) for k, v in self._crowns.items()}

    def get_user_crowns(self, *names: str) -> list[str]:
        for raw in names:
            key = str(raw or "").strip().lower().lstrip("@")
            if key and key in self._crowns:
                return list(self._crowns[key])
        return []

    async def update_crowns(self, hud_payload: Optional[dict[str, Any]] = None) -> dict[str, list[str]]:
        hud = hud_payload if isinstance(hud_payload, dict) else await self.bestiary.get_hud_payload()
        crowns: dict[str, list[str]] = {}

        sprint = hud.get("sprint") if isinstance(hud.get("sprint"), dict) else {}
        for row in sprint.get("top") or []:
            if not isinstance(row, dict):
                continue
            rank = int(row.get("rank", 0) or 0)
            crown_name = _RANK_CROWN_MAP.get(rank)
            ukey = str(row.get("username") or "").strip().lower().lstrip("@")
            if crown_name and ukey:
                bucket = crowns.setdefault(ukey, [])
                if crown_name not in bucket:
                    bucket.append(crown_name)

        heat = hud.get("heat") if isinstance(hud.get("heat"), dict) else {}
        if heat.get("has_leader"):
            ukey = str(heat.get("username") or "").strip().lower().lstrip("@")
            if ukey:
                bucket = crowns.setdefault(ukey, [])
                if "heat" not in bucket:
                    bucket.append("heat")

        changed = crowns != self._crowns
        self._crowns = crowns
        if changed:
            await self._broadcast({"type": "crowns_update", "crowns": self.get_crowns()})
        return self.get_crowns()

    # ------------------------------------------------------------------
    # YouTube member tenure tracking & emotes
    # ------------------------------------------------------------------

    async def record_youtube_member_months(self, username: str, months: int) -> int:
        ukey = str(username or "").strip().lower().lstrip("@")
        if not ukey:
            return 0
        raw = await self.db.get_counter(YT_MEMBER_MONTHS_KEY, {})
        data = dict(raw) if isinstance(raw, dict) else {}
        new_val = max(int(data.get(ukey, 0) or 0), max(0, int(months or 0)))
        data[ukey] = new_val
        await self.db.set_counter(YT_MEMBER_MONTHS_KEY, data)
        return new_val

    async def get_youtube_member_months(self, *names: str) -> int:
        raw = await self.db.get_counter(YT_MEMBER_MONTHS_KEY, {})
        if not isinstance(raw, dict):
            return 0
        for name in names:
            ukey = str(name or "").strip().lower().lstrip("@")
            if ukey and ukey in raw:
                return max(0, int(raw.get(ukey, 0) or 0))
        return 0

    async def get_member_badge_url(self, *names: str) -> str:
        months = await self.get_youtube_member_months(*names)
        return resolve_member_badge_url(months, self.yt_badges)

    def _match_yt_emotes(
        self, message: str, yt_emote_prefix: str, existing: list[dict[str, Any]]
    ) -> list[dict[str, Any]]:
        if not message or not self._emote_map:
            return list(existing)
        covered = [(e["start"], e["end"]) for e in existing if e["end"] > e["start"]]
        low_prefix = yt_emote_prefix.strip().lower()
        found = list(existing)
        for match in _COLON_EMOTE_RE.finditer(message):
            start, end = match.start(), match.end()
            if any(not (end <= cs or start >= ce) for cs, ce in covered):
                continue
            token = match.group(1).lower()
            emote = self._emote_map.get(token)
            if emote is None and low_prefix and token.startswith(low_prefix):
                emote = self._emote_map.get(token[len(low_prefix):])
            if emote is not None:
                found.append({
                    "name": emote["name"],
                    "url": emote["url"],
                    "start": start,
                    "end": end,
                })
                covered.append((start, end))
        found.sort(key=lambda e: e["start"])
        return found

    # ------------------------------------------------------------------
    # WebSocket lifecycle & fan-out
    # ------------------------------------------------------------------

    @property
    def client_count(self) -> int:
        return len(self._clients)

    async def connect(self, ws: WebSocket) -> None:
        await ws.accept()
        self._clients.add(ws)
        init_frame = {
            "type": "init",
            "config": await self.get_config(),
            "crowns": self.get_crowns(),
            "yt_emotes": list(self.yt_emotes),
            "history": list(self._history),
        }
        await ws.send_json(init_frame)

    def disconnect(self, ws: WebSocket) -> None:
        self._clients.discard(ws)

    async def _broadcast(self, frame: dict[str, Any]) -> None:
        dead: list[WebSocket] = []
        for ws in list(self._clients):
            try:
                await ws.send_json(frame)
            except Exception:
                dead.append(ws)
        for ws in dead:
            self._clients.discard(ws)

    async def clear_chat(self) -> None:
        self._history.clear()
        await self._broadcast({"type": "clear_chat"})

    # ------------------------------------------------------------------
    # Publishing chat messages, bot replies, events, and test previews
    # ------------------------------------------------------------------

    async def publish_chat(self, payload: dict[str, Any]) -> Optional[dict[str, Any]]:
        platform = str(payload.get("platform") or "twitch").strip().lower()
        username = str(payload.get("username") or payload.get("display_name") or "").strip()
        display_name = str(payload.get("display_name") or username).strip()
        message = str(payload.get("message") or "")

        if not username and not display_name:
            return None
        if (
            self.bot_username
            and (username.lower() == self.bot_username or display_name.lower() == self.bot_username)
        ):
            # Suppress raw Streamer.bot echoes; Hub-tagged publish_bot_reply() is authoritative.
            return None

        is_sub = bool(
            payload.get("is_subscriber")
            or payload.get("is_subscribed")
            or payload.get("is_member")
        )
        is_first_words = bool(payload.get("is_first_words", False))
        cmd_name, _ = parse_chat_command(message)
        emotes = _normalize_emotes(payload.get("emotes"))
        if platform == "youtube":
            cfg = await self.get_config()
            prefix = str((cfg.get("shared") or {}).get("yt_emote_prefix") or "")
            emotes = self._match_yt_emotes(message, prefix, emotes)

        badges = _normalize_badges(payload.get("badges"))
        member_badge_url = ""
        if platform == "youtube" and is_sub:
            raw_months = payload.get("member_months", payload.get("months"))
            if raw_months is not None:
                try:
                    m_int = int(raw_months or 0)
                    if m_int > 0:
                        await self.record_youtube_member_months(display_name or username, m_int)
                except (TypeError, ValueError):
                    pass
            member_badge_url = await self.get_member_badge_url(display_name, username)

        crowns = self.get_user_crowns(display_name, username)
        now = int(time.time())
        item = {
            "id": str(payload.get("message_id") or f"msg-{uuid.uuid4().hex[:10]}"),
            "ts": now,
            "platform": platform,
            "username": username,
            "display_name": display_name,
            "message": message,
            "user_color": str(payload.get("user_color") or ""),
            "is_mod": bool(payload.get("is_mod", False)),
            "is_broadcaster": bool(payload.get("is_broadcaster", False)),
            "is_subscriber": is_sub,
            "is_first_words": is_first_words,
            "is_command": cmd_name is not None,
            "command_name": cmd_name or "",
            "is_bot": False,
            "reply_cmd": "",
            "emotes": emotes,
            "badges": badges,
            "member_badge_url": member_badge_url,
            "crowns": crowns,
        }
        frame = {"type": "chat_message", "item": item}
        self._history.append(frame)
        await self._broadcast(frame)

        if is_first_words:
            await self.publish_event({
                "kind": "first_words",
                "platform": platform,
                "username": display_name or username,
                "title": "First Words",
                "subtitle": f"{display_name or username} joined the chat!",
                "amount_display": "",
                "message": "",
                "crowns": crowns,
            })

        return item

    async def publish_bot_reply(
        self, platform: str, text: str, reply_cmd: str = ""
    ) -> Optional[dict[str, Any]]:
        clean_text = str(text or "").strip()
        if not clean_text:
            return None
        plat = str(platform or "both").strip().lower()
        clean_cmd = _normalize_cmd_name(reply_cmd)
        item = {
            "id": f"bot-{uuid.uuid4().hex[:10]}",
            "ts": int(time.time()),
            "platform": plat,
            "username": self.bot_username,
            "display_name": self.bot_username,
            "message": clean_text,
            "user_color": "",
            "is_mod": True,
            "is_broadcaster": False,
            "is_subscriber": False,
            "is_first_words": False,
            "is_command": False,
            "command_name": "",
            "is_bot": True,
            "reply_cmd": clean_cmd,
            "emotes": [],
            "badges": [],
            "member_badge_url": "",
            "crowns": [],
        }
        frame = {"type": "chat_message", "item": item}
        self._history.append(frame)
        await self._broadcast(frame)
        return item

    async def publish_event(self, payload: dict[str, Any]) -> dict[str, Any]:
        kind = str(payload.get("kind") or "donation").strip().lower()
        platform = str(payload.get("platform") or "twitch").strip().lower()
        username = str(payload.get("username") or "Someone").strip()
        amount_display = str(payload.get("amount_display") or "").strip()
        message = str(payload.get("message") or "").strip()
        gift_name = str(payload.get("gift_name") or "").strip()
        count = max(1, int(payload.get("count", 1) or 1))
        months = max(0, int(payload.get("months", 0) or 0))
        title = str(payload.get("title") or "").strip()
        subtitle = str(payload.get("subtitle") or "").strip()

        if not title:
            if kind == "superchat":
                title = "Super Chat"
                subtitle = subtitle or f"{username} sent {amount_display}"
            elif kind == "supersticker":
                title = "Super Sticker"
                subtitle = subtitle or f"{username} sent {amount_display}"
            elif kind == "youtube_jewels":
                title = "YouTube Gift"
                gift_lbl = f"{count}x {gift_name}" if (gift_name and count > 1) else (gift_name or amount_display or "a gift")
                subtitle = subtitle or f"{username} sent {gift_lbl}"
            elif kind == "cheer":
                title = "Cheer"
                subtitle = subtitle or f"{username} cheered {amount_display}"
            elif kind == "tiktok_gift":
                title = "TikTok Gift"
                gift_lbl = f"{count}x {gift_name}" if gift_name else (amount_display or "a gift")
                subtitle = subtitle or f"{username} sent {gift_lbl}"
            elif kind in ("membership", "youtube_member", "youtube_membership"):
                title = "YouTube Member"
                m_txt = f" ({months}m)" if months > 0 else ""
                subtitle = subtitle or f"{username} joined{m_txt}"
            elif kind == "gifted_membership":
                title = "Gifted Memberships"
                subtitle = subtitle or f"{username} gifted {count}"
            elif kind in ("sub", "resub"):
                title = "Subscriber" if kind == "sub" else "Resub"
                m_txt = f" ({months}m)" if months > 1 else ""
                subtitle = subtitle or f"{username}{m_txt}"
            elif kind == "gifted_subs":
                title = "Gifted Subs"
                subtitle = subtitle or f"{username} gifted {count}"
            elif kind in ("follow", "tiktok_follow", "youtube_subscriber"):
                title = "New Follower"
                subtitle = subtitle or f"{username} followed!"
            elif kind == "first_words":
                title = "First Words"
                subtitle = subtitle or f"{username} joined the chat!"
            else:
                title = kind.replace("_", " ").title()
                subtitle = subtitle or f"{username} {amount_display}".strip()

        crowns = list(payload["crowns"]) if isinstance(payload.get("crowns"), list) else self.get_user_crowns(username)
        item = {
            "id": str(payload.get("id") or f"evt-{uuid.uuid4().hex[:10]}"),
            "ts": int(time.time()),
            "kind": kind,
            "platform": platform,
            "username": username,
            "title": title,
            "subtitle": subtitle,
            "amount_display": amount_display,
            "message": message,
            "crowns": crowns,
        }
        frame = {"type": "chat_event", "item": item}
        self._history.append(frame)
        await self._broadcast(frame)
        return item

    async def publish_test_event(
        self,
        kind: str,
        *,
        platform: Optional[str] = None,
        command_name: Optional[str] = None,
    ) -> dict[str, Any]:
        k = str(kind or "chat").strip().lower()
        plat = str(platform or "").strip().lower() or None
        cmd = _normalize_cmd_name(command_name) or "spawn"

        if k == "chat":
            res = await self.publish_chat({
                "platform": plat or "twitch",
                "username": "PixelHero",
                "display_name": "PixelHero",
                "message": "This run is going so smoothly, don't jinx it!",
                "user_color": "#60a5fa",
                "is_subscriber": True,
            })
            return {"type": "chat_message", "item": res}

        if k == "crown":
            item = {
                "id": f"test-crown-{uuid.uuid4().hex[:8]}",
                "ts": int(time.time()),
                "platform": plat or "twitch",
                "username": "SprintChamp",
                "display_name": "SprintChamp",
                "message": "Holding the gold & heat crowns this floor!",
                "user_color": "#f2b749",
                "is_mod": False,
                "is_broadcaster": False,
                "is_subscriber": True,
                "is_first_words": False,
                "is_command": False,
                "command_name": "",
                "is_bot": False,
                "reply_cmd": "",
                "emotes": [],
                "badges": [],
                "member_badge_url": "",
                "crowns": ["gold", "heat"],
            }
            frame = {"type": "chat_message", "item": item}
            self._history.append(frame)
            await self._broadcast(frame)
            return frame

        if k == "command":
            msg = f"!{cmd} rat" if cmd == "spawn" else f"!{cmd}"
            res = await self.publish_chat({
                "platform": plat or "twitch",
                "username": "DungeonFan",
                "display_name": "DungeonFan",
                "message": msg,
                "user_color": "#a78bfa",
            })
            return {"type": "chat_message", "item": res}

        if k == "bot_reply":
            res = await self.publish_bot_reply(
                plat or "twitch",
                f"@DungeonFan executed !{cmd}! (195 pts left)",
                reply_cmd=cmd,
            )
            return {"type": "chat_message", "item": res}

        if k == "gift":
            res = await self.publish_event({
                "kind": "tiktok_gift",
                "platform": plat or "tiktok",
                "username": "GiftWizard",
                "amount_display": "$2.50",
                "count": 5,
                "gift_name": "Rose",
                "message": "Good luck on Yog!",
            })
            return {"type": "chat_event", "item": res}

        if k == "donation":
            use_plat = plat or "youtube"
            res = await self.publish_event({
                "kind": "cheer" if use_plat == "twitch" else "superchat",
                "platform": use_plat,
                "username": "BigTipper",
                "amount_display": "$5.00",
                "message": "Buy yourself a healing potion!",
            })
            return {"type": "chat_event", "item": res}

        if k == "follow":
            use_plat = plat or "tiktok"
            res = await self.publish_event({
                "kind": "tiktok_follow" if use_plat == "tiktok" else "follow",
                "platform": use_plat,
                "username": "NewDelver",
            })
            return {"type": "chat_event", "item": res}

        if k == "first_words":
            res = await self.publish_chat({
                "platform": plat or "youtube",
                "username": "FreshViewer",
                "display_name": "FreshViewer",
                "message": "Hey everyone! First time catching you live.",
                "user_color": "#34d399",
                "is_first_words": True,
            })
            return {"type": "chat_message", "item": res}

        if k == "yt_emote":
            cfg = await self.get_config()
            prefix = str((cfg.get("shared") or {}).get("yt_emote_prefix") or "")
            sample_names = [e["name"] for e in self.yt_emotes[:3]] or ["GOOD", "DaltonPog", "AmuletBack"]
            msg_tokens = " ".join(f":{prefix}{n}:" for n in sample_names)
            message = f"Huge play! {msg_tokens}"
            emotes = self._match_yt_emotes(message, prefix, [])
            item = {
                "id": f"test-yt-{uuid.uuid4().hex[:8]}",
                "ts": int(time.time()),
                "platform": "youtube",
                "username": "MemberKnight",
                "display_name": "MemberKnight",
                "message": message,
                "user_color": "#ff4e45",
                "is_mod": False,
                "is_broadcaster": False,
                "is_subscriber": True,
                "is_first_words": False,
                "is_command": False,
                "command_name": "",
                "is_bot": False,
                "reply_cmd": "",
                "emotes": emotes,
                "badges": [],
                "member_badge_url": resolve_member_badge_url(12, self.yt_badges),
                "crowns": [],
            }
            frame = {"type": "chat_message", "item": item}
            self._history.append(frame)
            await self._broadcast(frame)
            return frame

        raise ValueError(f"Unsupported test event kind: {kind!r}")
