"""Outbound OBS WebSocket v5 bridge (:4455): auth, scene relay, inventory crop, and dynamic UI rules."""
from __future__ import annotations

import asyncio
import base64
import hashlib
import json
import logging
import uuid
from typing import Any, Awaitable, Callable, Optional

import websockets

from hub.app.db import DEFAULT_OBS_INV_LAYOUT, DEFAULT_OBS_UI_ACTIONS, HubDatabase

logger = logging.getLogger("hub.obs_ws")


def compute_obs_auth(password: str, salt: str, challenge: str) -> str:
    """Compute OBS WebSocket v5 SHA256 authentication response."""
    secret_hash = hashlib.sha256((password + salt).encode("utf-8")).digest()
    secret_b64 = base64.b64encode(secret_hash).decode("ascii")
    auth_hash = hashlib.sha256((secret_b64 + challenge).encode("utf-8")).digest()
    return base64.b64encode(auth_hash).decode("ascii")


def compute_obs_crop(item_info: Optional[dict[str, Any]], inv_cfg: dict[str, Any]) -> tuple[int, bool]:
    """Compute (crop_top, mask_enabled) from game item_info geometry and obs_ui_rules.inv_layout."""
    scale = float(inv_cfg.get("ui_to_obs_scale", 1.0) or 1.0)
    closed = int(inv_cfg.get("crop_top_closed", 683))
    expand_most = int(inv_cfg.get("crop_top_min", 380))
    boost = int(inv_cfg.get("crop_top_boost", 0))
    top_for_min = float(inv_cfg.get("game_top_at_crop_min", 70))
    top_for_closed = float(inv_cfg.get("game_top_at_crop_closed", 215))
    full_expand_top = float(inv_cfg.get("full_expand_top_max", 100))
    full_expand_height = float(inv_cfg.get("full_expand_height_min", 130))
    short_height = float(inv_cfg.get("short_box_height_max", 85))
    short_crop_add = int(inv_cfg.get("short_box_crop_add", 250))
    no_expand_max_h = float(inv_cfg.get("no_expand_max_height", 100))

    if not item_info or not item_info.get("open"):
        return closed, True

    item_top = float(item_info.get("top", 0) or 0) * scale
    height = float(item_info.get("height", 0) or 0) * scale
    inv_top = float(item_info.get("inv_top", 0) or 0) * scale

    if height > 0 and height <= no_expand_max_h:
        return closed, True

    if inv_cfg.get("skip_expand_above_inv", False) and inv_top > 0:
        item_bottom = float(item_info.get("bottom", 0) or 0) * scale
        if item_bottom <= inv_top:
            return closed, False

    if top_for_closed <= top_for_min:
        crop = expand_most
    else:
        t = (item_top - top_for_min) / (top_for_closed - top_for_min)
        t = max(0.0, min(1.0, t))
        crop = int(round(expand_most + t * (closed - expand_most)))
    crop = max(expand_most, min(closed, crop + boost))

    if item_top <= full_expand_top and height >= full_expand_height:
        crop = min(crop, expand_most)
    elif height <= short_height:
        crop = max(crop, expand_most + short_crop_add)
    return crop, False


KNOWN_UI_SCENES: tuple[str, ...] = (
    "game",
    "alchemy",
    "journal",
    "interlevel",
    "title",
    "start",
    "hero_select",
    "rankings",
    "play_along_lobby",
    "welcome",
)

_UI_SCENE_ALIASES: dict[str, str] = {
    "playalonglobby": "play_along_lobby",
    "playalonglobbyscene": "play_along_lobby",
}


def normalize_ui_scene(scene: str) -> str:
    """Normalize a Game WS ui_state scene identifier (including legacy Play Along lobby aliases)."""
    scene_id = str(scene or "unknown").strip().lower() or "unknown"
    return _UI_SCENE_ALIASES.get(scene_id, scene_id)


def compute_obs_ui_actions(
    scene: str, open_windows: list[str], ui_cfg: dict[str, Any]
) -> list[dict[str, Any]]:
    """Evaluate dynamic OBS If/Then rules from obs_ui_rules.ui_actions against game ui_state."""
    scene_id = normalize_ui_scene(scene)
    win_set = {str(w).strip().lower() for w in (open_windows or []) if w}
    out: list[dict[str, Any]] = []
    for raw in ui_cfg.get("actions") or []:
        if not isinstance(raw, dict) or not raw.get("enabled", True):
            continue
        scene_name = str(raw.get("scene_name") or "").strip()
        source_name = str(raw.get("source_name") or "").strip()
        if not scene_name or not source_name:
            continue
        when = raw.get("when") if isinstance(raw.get("when"), dict) else {}
        then = raw.get("then") if isinstance(raw.get("then"), dict) else {}
        when_scenes = {normalize_ui_scene(s) for s in (when.get("scenes") or []) if s}
        when_windows = {str(w).strip().lower() for w in (when.get("windows") or []) if w}
        matched = (scene_id in when_scenes) or bool(win_set & when_windows)

        visible = then.get("visible")
        filters = then.get("filters") if isinstance(then.get("filters"), list) else []
        eff_visible = None
        if isinstance(visible, bool):
            eff_visible = visible if matched else (not visible)
        eff_filters = []
        for f in filters:
            if isinstance(f, dict) and f.get("name"):
                f_en = bool(f.get("enabled", True))
                eff_filters.append({"name": str(f["name"]), "enabled": f_en if matched else (not f_en)})

        out.append({
            "scene_name": scene_name,
            "source_name": source_name,
            "scene_item_id": raw.get("scene_item_id"),
            "enabled": eff_visible,
            "filters": eff_filters,
            "matched": matched,
        })
    return out


class OBSWSBridge:
    """Outbound OBS WebSocket v5 client (:4455) owned by Stream Hub."""

    def __init__(
        self,
        db: HubDatabase,
        *,
        url: str = "ws://127.0.0.1:4455",
        password: str = "",
        reconnect_sec: float = 3.0,
        on_connection_change: Optional[Callable[[bool], Awaitable[None]]] = None,
        on_scene_changed: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
    ):
        self.db = db
        self.url = url
        self.password = password
        self.reconnect_sec = max(1.0, float(reconnect_sec))
        self._on_connection_change = on_connection_change
        self._on_scene_changed = on_scene_changed

        self.connected: bool = False
        self.current_scene: str = ""
        self._ws: Any = None
        self._task: Optional[asyncio.Task[None]] = None
        self._stop_event = asyncio.Event()
        self._pending: dict[str, asyncio.Future[dict[str, Any]]] = {}
        self._scene_item_cache: dict[tuple[str, str], int] = {}

    def start(self) -> None:
        if self._task is None or self._task.done():
            self._stop_event.clear()
            self._task = asyncio.create_task(self._run_loop(), name="obs_ws_bridge")

    async def stop(self) -> None:
        self._stop_event.set()
        if self._ws is not None:
            try:
                await self._ws.close()
            except Exception:
                pass
        if self._task is not None:
            self._task.cancel()
            try:
                await self._task
            except asyncio.CancelledError:
                pass
            self._task = None
        await self._set_connected(False)

    async def _set_connected(self, value: bool) -> None:
        if self.connected == value:
            return
        self.connected = value
        if not value:
            self._scene_item_cache.clear()
            for fut in self._pending.values():
                if not fut.done():
                    fut.set_result({"ok": False})
            self._pending.clear()
        if self._on_connection_change is not None:
            await self._on_connection_change(value)

    async def _run_loop(self) -> None:
        while not self._stop_event.is_set():
            was_connected = False
            try:
                async with websockets.connect(self.url, ping_interval=20, ping_timeout=10) as ws:
                    self._ws = ws
                    # Step 1: Receive Hello (op 0)
                    raw_hello = await asyncio.wait_for(ws.recv(), timeout=5.0)
                    hello = json.loads(raw_hello)
                    if hello.get("op") != 0:
                        continue
                    hello_data = hello.get("d") or {}
                    identify_d: dict[str, Any] = {"rpcVersion": 1}
                    auth_info = hello_data.get("authentication")
                    if isinstance(auth_info, dict) and auth_info.get("challenge"):
                        identify_d["authentication"] = compute_obs_auth(
                            self.password,
                            str(auth_info.get("salt") or ""),
                            str(auth_info.get("challenge") or ""),
                        )
                    await ws.send(json.dumps({"op": 1, "d": identify_d}))
                    raw_id = await asyncio.wait_for(ws.recv(), timeout=5.0)
                    ident = json.loads(raw_id)
                    if ident.get("op") != 2:
                        continue

                    await self._set_connected(True)
                    was_connected = True
                    logger.info("Connected to OBS WS v5 at %s", self.url)
                    # Query current scene in background after reader starts
                    asyncio.create_task(self._fetch_initial_scene())

                    async for raw in ws:
                        try:
                            msg = json.loads(raw)
                        except json.JSONDecodeError:
                            continue
                        await self._handle_obs_frame(msg)
            except asyncio.CancelledError:
                break
            except Exception as exc:
                if was_connected:
                    logger.warning("OBS WS disconnected (%s): %s", self.url, exc)
                else:
                    logger.debug("OBS WS connect retry (%s): %s", self.url, exc)
            finally:
                self._ws = None
                await self._set_connected(False)

            try:
                await asyncio.wait_for(self._stop_event.wait(), timeout=self.reconnect_sec)
            except asyncio.TimeoutError:
                pass

    async def _fetch_initial_scene(self) -> None:
        resp = await self.send_request("GetCurrentProgramScene", {})
        scene_name = str((resp.get("responseData") or {}).get("currentProgramSceneName") or "")
        if scene_name:
            await self.handle_scene_changed(scene_name, obs_connected=True)

    async def _handle_obs_frame(self, msg: dict[str, Any]) -> None:
        op = msg.get("op")
        d = msg.get("d") or {}
        if op == 7:
            # RequestResponse
            req_id = str(d.get("requestId") or "")
            fut = self._pending.pop(req_id, None)
            if fut is not None and not fut.done():
                fut.set_result(d)
        elif op == 5:
            # Event
            ev_type = str(d.get("eventType") or "")
            ev_data = d.get("eventData") or {}
            if ev_type == "CurrentProgramSceneChanged":
                scene_name = str(ev_data.get("sceneName") or "")
                await self.handle_scene_changed(scene_name, obs_connected=True)

    async def handle_scene_changed(self, scene_name: str, *, obs_connected: Optional[bool] = None) -> None:
        self.current_scene = scene_name
        payload = {
            "scene_name": scene_name,
            "obs_connected": self.connected if obs_connected is None else bool(obs_connected),
        }
        if self._on_scene_changed is not None:
            await self._on_scene_changed(payload)

    async def send_request(
        self, request_type: str, request_data: Optional[dict[str, Any]] = None, timeout: float = 3.0
    ) -> dict[str, Any]:
        if not self.connected or self._ws is None:
            return {"ok": False}
        req_id = uuid.uuid4().hex[:12]
        loop = asyncio.get_running_loop()
        fut: asyncio.Future[dict[str, Any]] = loop.create_future()
        self._pending[req_id] = fut
        frame = {
            "op": 6,
            "d": {
                "requestType": request_type,
                "requestId": req_id,
                "requestData": request_data or {},
            },
        }
        try:
            await self._ws.send(json.dumps(frame))
            return await asyncio.wait_for(fut, timeout=timeout)
        except Exception:
            self._pending.pop(req_id, None)
            return {"ok": False}

    async def _lookup_scene_item_id(
        self, scene_name: str, source_name: str, configured_id: Optional[int]
    ) -> Optional[int]:
        if configured_id is not None:
            return int(configured_id)
        cache_key = (scene_name, source_name)
        if cache_key in self._scene_item_cache:
            return self._scene_item_cache[cache_key]
        resp = await self.send_request(
            "GetSceneItemId", {"sceneName": scene_name, "sourceName": source_name}
        )
        item_id = (resp.get("responseData") or {}).get("sceneItemId")
        if item_id is not None:
            self._scene_item_cache[cache_key] = int(item_id)
            return int(item_id)
        return None

    async def apply_ui_layout(self, data: dict[str, Any]) -> None:
        """Apply Game WS `ui_layout` inventory crop rules to OBS."""
        inv_cfg = await self.db.get_obs_rule("inv_layout", DEFAULT_OBS_INV_LAYOUT)
        if not inv_cfg.get("enabled", False) or not self.connected:
            return
        crop_top, mask_enabled = compute_obs_crop(data.get("item_info"), inv_cfg)
        source_group = str(inv_cfg.get("source_group") or "INGAME - INV")
        filter_crop = str(inv_cfg.get("filter_crop") or "Crop/Pad")
        source_hud = str(inv_cfg.get("source_hud") or source_group)
        filter_mask = str(inv_cfg.get("filter_mask") or "Image Mask/Blend")

        await self.send_request(
            "SetSourceFilterSettings",
            {
                "sourceName": source_group,
                "filterName": filter_crop,
                "filterSettings": {"top": int(crop_top)},
                "overlay": True,
            },
        )
        if filter_mask:
            await self.send_request(
                "SetSourceFilterEnabled",
                {
                    "sourceName": source_hud,
                    "filterName": filter_mask,
                    "filterEnabled": bool(mask_enabled),
                },
            )

    async def apply_ui_state(self, data: dict[str, Any]) -> None:
        """Apply Game WS `ui_state` dynamic visibility/filter rules to OBS."""
        ui_cfg = await self.db.get_obs_rule("ui_actions", DEFAULT_OBS_UI_ACTIONS)
        if not ui_cfg.get("enabled", False) or not self.connected:
            return
        rows = compute_obs_ui_actions(
            str(data.get("scene") or ""),
            list(data.get("open_windows") or []),
            ui_cfg,
        )
        for row in rows:
            if row["enabled"] is not None:
                item_id = await self._lookup_scene_item_id(
                    row["scene_name"], row["source_name"], row["scene_item_id"]
                )
                if item_id is not None:
                    await self.send_request(
                        "SetSceneItemEnabled",
                        {
                            "sceneName": row["scene_name"],
                            "sceneItemId": item_id,
                            "sceneItemEnabled": bool(row["enabled"]),
                        },
                    )
            for f in row["filters"]:
                await self.send_request(
                    "SetSourceFilterEnabled",
                    {
                        "sourceName": row["source_name"],
                        "filterName": f["name"],
                        "filterEnabled": bool(f["enabled"]),
                    },
                )
