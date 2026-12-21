"""HubRuntime container wiring all SQLite services and WebSocket/HTTP bridges together."""
from __future__ import annotations

import collections
import time
from typing import Any, Optional

from fastapi import WebSocket

from hub.app.bridges.companion_ws import CompanionWSBridge
from hub.app.bridges.game_ws import GameWSBridge
from hub.app.bridges.obs_ws import OBSWSBridge
from hub.app.bridges.streamerbot_ws import StreamerbotWSBridge
from hub.app.bridges.tiktok_live import TikTokLiveBridge
from hub.app.bridges.viewer_counts import ViewerCountsService
from hub.app.config import HubSettings, load_settings
from hub.app.db import HubDatabase
from hub.app.services.bestiary import BestiaryService
from hub.app.services.chat_overlay import ChatOverlayService
from hub.app.services.earnings import EarningsService
from hub.app.services.economy import EconomyService
from hub.app.services.hero_name import HeroNameService
from hub.app.services.playalong import PlayAlongService
from hub.app.services.polls import CustomPollService
from hub.app.services.promos import PromoService
from hub.app.services.settings_store import SettingsStore


class HubRuntime:
    """Single dependency container owned by FastAPI app.state.hub."""

    def __init__(self, settings: Optional[HubSettings] = None):
        self.settings = settings or load_settings()
        self.db = HubDatabase(self.settings.db_path)

        # Live inspector ring buffer + connected browser WS clients
        self._inspector_events: collections.deque[dict[str, Any]] = collections.deque(maxlen=300)
        self._inspector_clients: set[WebSocket] = set()

        # Services
        self.promos = PromoService(
            self.db,
            on_promo_change=self._on_promo_change,
            on_spend_change=self._on_spend_change,
        )
        self.settings_store = SettingsStore(
            self.db,
            on_settings_sync=self._on_settings_sync,
        )
        self.hero_name = HeroNameService(
            self.db,
            bot_username=self.settings.bot_username,
            on_poll_create=self._on_hero_poll_create,
            on_poll_end=self._on_hero_poll_end,
            on_set_hero_name=self._on_set_hero_name,
            on_announce=self._on_hero_name_announce,
            on_companion_event=self._broadcast_companion,
        )
        self.polls = CustomPollService(
            self.db,
            on_poll_create=self._on_hero_poll_create,
            on_poll_end=self._on_hero_poll_end,
            on_announce=self._on_custom_poll_announce,
            is_other_poll_active=self._is_hero_poll_active,
        )
        self.bestiary = BestiaryService(
            self.db,
            self.promos,
            on_bestiary_update=self._on_bestiary_update,
            on_summon_march=self._on_summon_march,
            on_play_sfx=self._on_play_sfx,
            grant_sprint_donor=self._grant_sprint_donor,
        )
        self.earnings = EarningsService(
            self.db,
            on_earnings_update=self._on_earnings_update,
            on_paid_notice=self._on_paid_notice,
            on_play_sfx=self._on_play_sfx,
            on_tts_speak=self._on_tts_speak,
            get_donation_multiplier=self._get_donation_multiplier,
        )
        self.chat_overlay = ChatOverlayService(
            self.db,
            self.bestiary,
            bot_username=self.settings.bot_username,
        )
        self.economy = EconomyService(
            self.db,
            self.promos,
            self.bestiary,
            self.hero_name,
            bot_username=self.settings.bot_username,
            commands_doc_url=self.settings.commands_doc_url,
            get_game_snapshot=lambda: self.game_ws.snapshot,
            send_game_command=self._send_game_command,
            on_companion_event=self._broadcast_companion,
            on_chat_reply=self._send_chat_reply,
            on_bot_reply=self._on_bot_reply,
            on_tts_speak=self._on_tts_speak,
        )
        self.playalong = PlayAlongService(
            self.db,
            self.economy,
            self.promos,
            self.bestiary,
        )
        self.economy._on_link_command = self.playalong.redeem_link_code

        # Bridges
        self.game_ws = GameWSBridge(
            self.settings.game_ws_url,
            command_timeout_sec=self.settings.game_command_timeout_sec,
            on_connection_change=self._on_bridge_connection_change,
            on_snapshot=self._on_game_snapshot,
            on_ui_state=self._on_game_ui_state,
            on_ui_layout=self._on_game_ui_layout,
            on_game_event=self._on_game_event,
        )
        self.obs_ws = OBSWSBridge(
            self.db,
            url=self.settings.obs_ws_url,
            password=self.settings.obs_ws_password,
            on_connection_change=self._on_bridge_connection_change,
            on_scene_changed=self._on_obs_scene_changed,
        )
        self.streamerbot_ws = StreamerbotWSBridge(
            on_connection_change=self._on_bridge_connection_change,
            on_chat_message=self._handle_inbound_chat,
            on_donation_event=self._handle_donation_payload,
            on_community_event=self._handle_community_event,
            on_passive_earn_batch=self.economy.handle_passive_earn_batch,
            on_stream_lifecycle=self.economy.handle_stream_lifecycle,
            on_poll_status=self._route_poll_status,
            on_poll_update=self._route_poll_update,
            on_poll_result=self._route_poll_result,
            on_inspector_event=self.record_inspector_event,
        )
        self.viewer_counts = ViewerCountsService(
            self.settings,
            on_counts_update=self._on_viewer_counts_update,
        )
        self.tiktok_live = TikTokLiveBridge(
            self.settings.tiktok_username,
            eulerstream_api_key=self.settings.eulerstream_api_key,
            tiktok_cents_per_coin=self.settings.tiktok_cents_per_coin,
            poll_interval_sec=self.settings.tiktok_poll_interval_sec,
            on_connection_change=self._on_bridge_connection_change,
            on_tiktok_viewers=self.viewer_counts.update_tiktok,
            on_chat_message=self._handle_inbound_chat,
            on_donation_event=self._handle_donation_payload,
            on_community_event=self._handle_community_event,
            on_inspector_event=self.record_inspector_event,
        )
        self.companion_ws = CompanionWSBridge(
            build_state_sync=self.build_state_sync,
            on_settings_update=self._handle_companion_settings_update,
            on_profile_select=self._handle_companion_profile_select,
            on_profile_save=self._handle_companion_profile_save,
            on_profile_delete=self._handle_companion_profile_delete,
            on_earnings_action=self.earnings.handle_companion_action,
            on_inspector_event=self.record_inspector_event,
        )

    async def start(self) -> None:
        await self.db.connect()
        await self.chat_overlay.update_crowns()
        if self.settings.enable_outbound_bridges:
            self.game_ws.start()
            self.obs_ws.start()
            self.tiktok_live.start()
            self.viewer_counts.start()

    async def stop(self) -> None:
        await self.polls.stop()
        await self.hero_name.stop()
        await self.viewer_counts.stop()
        await self.tiktok_live.stop()
        await self.obs_ws.stop()
        await self.game_ws.stop()
        await self.db.close()

    # ------------------------------------------------------------------
    # State snapshots & callbacks
    # ------------------------------------------------------------------

    def get_connections_payload(self) -> dict[str, bool]:
        return {
            "game_connected": self.game_ws.connected,
            "obs_connected": self.obs_ws.connected,
            "streamerbot_connected": self.streamerbot_ws.connected,
            "tiktok_connected": self.tiktok_live.connected,
        }

    async def build_state_sync(self) -> dict[str, Any]:
        """Build atomic WIRE_CONTRACT §1.1 `state_sync` payload for Godot Companion."""
        s_state = await self.settings_store.get_state()
        return {
            "active_profile": s_state["active_profile"],
            "profiles": s_state["profiles"],
            "settings_revision": s_state["settings_revision"],
            "settings": s_state["settings"],
            "connections": self.get_connections_payload(),
            "obs_scene": self.obs_ws.current_scene,
            "game_snapshot": self.game_ws.snapshot,
            "bestiary": await self.bestiary.get_hud_payload(),
            "earnings": await self.earnings.get_snapshot(),
            "viewer_counts": self.viewer_counts.get_payload(),
            "promos": await self.promos.get_promo_state(),
            "spend_enabled": await self.promos.get_spend_enabled(),
            "counters": await self.economy.get_counters_payload(),
            "hero_name": await self.hero_name.get_summary(),
        }

    async def _broadcast_companion(self, msg_type: str, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast(msg_type, payload)

    async def _on_bridge_connection_change(self, _connected: bool) -> None:
        await self.companion_ws.broadcast("connection_status", self.get_connections_payload())

    async def _on_promo_change(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("promo_state", payload)

    async def _on_spend_change(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("spend_state", payload)

    async def _on_settings_sync(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("settings_sync", payload)

    async def _on_bestiary_update(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("bestiary_update", payload)
        await self.chat_overlay.update_crowns(payload)

    async def _on_summon_march(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("summon_march", payload)

    async def _on_earnings_update(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("earnings_update", payload)

    async def _on_paid_notice(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("paid_notice", payload)

    async def _on_play_sfx(self, sound_id: str, volume_scale: float = 1.0, force: bool = False) -> None:
        await self.companion_ws.broadcast(
            "play_sfx",
            {
                "sound_id": str(sound_id),
                "volume_scale": float(volume_scale),
                "force": bool(force),
            },
        )

    async def _on_viewer_counts_update(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("viewer_counts", payload)

    async def _on_obs_scene_changed(self, payload: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("obs_scene_changed", payload)

    async def _on_game_snapshot(self, snap: dict[str, Any]) -> None:
        await self.companion_ws.broadcast("game_snapshot", snap)

    async def _on_game_ui_state(self, data: dict[str, Any]) -> None:
        await self.obs_ws.apply_ui_state(data)

    async def _on_game_ui_layout(self, data: dict[str, Any]) -> None:
        await self.obs_ws.apply_ui_layout(data)

    async def _on_game_event(self, event_type: str, data: dict[str, Any]) -> None:
        await self.economy.handle_game_event(event_type, data)

    async def _send_game_command(self, cmd: str, params: dict[str, Any]) -> dict[str, Any]:
        return await self.game_ws.send_command(cmd, params)

    async def _send_chat_reply(self, platform: str, text: str, reply_to_id: Optional[str]) -> None:
        await self.streamerbot_ws.send_chat_reply(platform, text, reply_to_id=reply_to_id)

    async def _on_tts_speak(self, text: str, voice_alias: Optional[str], priority: str) -> None:
        await self.streamerbot_ws.send_tts_speak(text, voice_alias=voice_alias, priority=priority)

    async def _on_hero_poll_create(self, payload: dict[str, Any]) -> None:
        await self.streamerbot_ws.send_poll_create(
            poll_id=str(payload.get("poll_id") or ""),
            title=str(payload.get("title") or "Name the hero"),
            options=list(payload.get("options") or []),
            duration_sec=int(payload.get("duration_sec", 60) or 60),
            platforms=list(payload.get("platforms") or ["twitch", "youtube"]),
            channel_points_per_vote=int(payload.get("channel_points_per_vote", 0) or 0),
        )

    async def _on_hero_poll_end(self, payload: dict[str, Any]) -> None:
        await self.streamerbot_ws.send_poll_end(
            poll_id=str(payload.get("poll_id") or ""),
            platforms=list(payload.get("platforms") or ["youtube"]),
            twitch_poll_id=str(payload.get("twitch_poll_id") or ""),
        )

    async def _on_set_hero_name(self, name: str) -> dict[str, Any]:
        return await self.game_ws.send_command("set_hero_name", {"name": name})

    async def _on_hero_name_announce(self, text: str) -> None:
        await self.streamerbot_ws.send_chat_reply("both", text)

    async def _on_custom_poll_announce(self, platform: str, text: str) -> None:
        await self.streamerbot_ws.send_chat_reply(platform, text)

    async def _is_hero_poll_active(self) -> bool:
        summary = await self.hero_name.get_summary()
        return bool(summary.get("poll_active"))

    async def _dispatch_poll_event(self, method_name: str, payload: dict[str, Any]) -> dict[str, Any]:
        poll_id = str(payload.get("poll_id") or "").strip()
        if poll_id.startswith("cpoll-"):
            return await getattr(self.polls, method_name)(payload)
        if poll_id.startswith("poll-"):
            return await getattr(self.hero_name, method_name)(payload)

        if await self.polls.is_active():
            res = await getattr(self.polls, method_name)(payload)
            if not res.get("ignored"):
                return res
            if await self._is_hero_poll_active():
                return await getattr(self.hero_name, method_name)(payload)
            return res

        return await getattr(self.hero_name, method_name)(payload)

    async def _route_poll_status(self, payload: dict[str, Any]) -> dict[str, Any]:
        return await self._dispatch_poll_event("handle_poll_status", payload)

    async def _route_poll_update(self, payload: dict[str, Any]) -> dict[str, Any]:
        return await self._dispatch_poll_event("handle_poll_update", payload)

    async def _route_poll_result(self, payload: dict[str, Any]) -> dict[str, Any]:
        return await self._dispatch_poll_event("handle_poll_result", payload)

    async def _grant_sprint_donor(self, username: str, amount: int) -> None:
        await self.economy.grant_flat_donor_points(username, amount)

    async def _get_donation_multiplier(self, username: str, is_sub: bool, is_sponsor: bool) -> int:
        return await self.economy.get_donation_multiplier(username, is_sub, is_sponsor)

    async def _handle_inbound_chat(self, payload: dict[str, Any]) -> dict[str, Any]:
        await self.chat_overlay.publish_chat(payload)
        return await self.economy.handle_chat_message(payload)

    async def _on_bot_reply(self, platform: str, text: str, reply_cmd: str) -> None:
        await self.chat_overlay.publish_bot_reply(platform, text, reply_cmd)

    async def _handle_community_event(self, payload: dict[str, Any]) -> dict[str, Any]:
        plat = str(payload.get("platform") or "twitch").strip().lower()
        kind = str(payload.get("kind") or "follow").strip().lower()
        username = str(payload.get("username") or "").strip()
        months = int(payload.get("months", 0) or 0)
        if plat == "youtube" and kind in ("youtube_member", "youtube_membership", "membership") and username:
            await self.chat_overlay.record_youtube_member_months(username, max(0, months))
        res = await self.economy.handle_community_event(payload)
        if not res.get("ignored") and kind in (
            "follow",
            "youtube_subscriber",
            "tiktok_follow",
            "youtube_member",
            "youtube_membership",
        ):
            await self.chat_overlay.publish_event(
                {
                    "kind": kind,
                    "platform": plat,
                    "username": username,
                    "months": months,
                    "message": str(payload.get("message") or ""),
                }
            )
        return res

    async def _handle_donation_payload(self, payload: dict[str, Any]) -> dict[str, Any]:
        is_test = bool(payload.get("is_test", False))
        res = await self.earnings.record_donation(
            platform=str(payload.get("platform") or "youtube"),
            kind=str(payload.get("kind") or "superchat"),
            username=str(payload.get("username") or ""),
            amount_cents=payload.get("amount_cents"),
            count=int(payload.get("count", 1) or 1),
            tier=str(payload.get("tier") or ""),
            months=int(payload.get("months", 0) or 0),
            bits=int(payload.get("bits", 0) or 0),
            message=str(payload.get("message") or ""),
            gift_name=str(payload.get("gift_name") or ""),
            event_id=payload.get("event_id"),
            is_subscribed=bool(payload.get("is_subscribed", False)),
            is_sponsor=bool(payload.get("is_sponsor", False)),
            is_test=is_test,
        )
        plat = str(payload.get("platform") or "youtube").strip().lower()
        kind = str(payload.get("kind") or "superchat").strip().lower()
        username = str(payload.get("username") or "").strip()
        months = int(payload.get("months", 0) or 0)
        if not is_test and plat == "youtube" and kind in ("membership", "youtube_member", "youtube_membership", "resub") and username:
            if months > 0:
                await self.chat_overlay.record_youtube_member_months(username, months)
        if not res.get("duplicate") and kind != "manual":
            notice = res.get("paid_notice") or {}
            await self.chat_overlay.publish_event(
                {
                    "kind": kind,
                    "platform": plat,
                    "username": username or str(notice.get("username") or "Anonymous"),
                    "amount_display": str(notice.get("amount_display") or ""),
                    "count": int(payload.get("count", 1) or 1),
                    "months": months,
                    "gift_name": str(payload.get("gift_name") or ""),
                    "message": str(payload.get("message") or ""),
                }
            )
        return res

    async def _handle_companion_settings_update(self, payload: dict[str, Any]) -> dict[str, Any]:
        return await self.settings_store.update_settings(
            settings=payload["settings"],
            profile_name=payload.get("profile_name"),
            base_revision=payload.get("base_revision"),
            source="companion",
            merge=True,
        )

    async def _handle_companion_profile_select(self, payload: dict[str, Any]) -> Optional[dict[str, Any]]:
        return await self.settings_store.select_profile(
            str(payload["profile_name"]), source="companion"
        )

    async def _handle_companion_profile_save(self, payload: dict[str, Any]) -> dict[str, Any]:
        return await self.settings_store.save_profile(
            str(payload["profile_name"]),
            payload.get("settings"),
            activate=True,
            source="companion",
        )

    async def _handle_companion_profile_delete(self, payload: dict[str, Any]) -> bool:
        ok, _ = await self.settings_store.delete_profile(
            str(payload["profile_name"]), source="companion"
        )
        return ok

    # ------------------------------------------------------------------
    # Live Inspector feed
    # ------------------------------------------------------------------

    async def record_inspector_event(self, entry: dict[str, Any]) -> None:
        item = {"ts": int(time.time()), **entry}
        self._inspector_events.append(item)
        dead: list[WebSocket] = []
        for ws in list(self._inspector_clients):
            try:
                await ws.send_json(item)
            except Exception:
                dead.append(ws)
        for ws in dead:
            self._inspector_clients.discard(ws)

    def get_recent_inspector_events(self, limit: int = 100) -> list[dict[str, Any]]:
        return list(self._inspector_events)[-max(1, min(300, int(limit))):]

    async def connect_inspector(self, ws: WebSocket) -> None:
        await ws.accept()
        self._inspector_clients.add(ws)
        await ws.send_json({"type": "backlog", "events": self.get_recent_inspector_events(100)})

    def disconnect_inspector(self, ws: WebSocket) -> None:
        self._inspector_clients.discard(ws)
