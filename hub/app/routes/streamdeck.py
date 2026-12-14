"""Silent HTTP Stream Deck endpoints (/api/streamdeck/*) per WIRE_CONTRACT.md §5."""
from __future__ import annotations

from typing import Any, Optional

from fastapi import APIRouter, Body, Request
from fastapi.responses import JSONResponse

from hub.app.runtime import HubRuntime

router = APIRouter(prefix="/api/streamdeck", tags=["streamdeck"])

DEBUG_ACTION_MAP: dict[str, str] = {
    "heal-all": "streamer_heal_all",
    "give-bags": "streamer_give_bags",
    "identify-all": "streamer_identify_all",
    "reveal-map": "streamer_reveal_map",
    "goto-stairs-down": "streamer_goto_stairs_down",
    "goto-stairs-up": "streamer_goto_stairs_up",
    "set-level": "streamer_set_hero_level",
    "goto-floor": "streamer_goto_floor",
    "buff": "streamer_apply_buff",
    "debuff": "streamer_apply_debuff",
}

COMPANION_TOGGLE_TARGETS: dict[str, tuple[str, str, bool]] = {
    "starting_soon": ("ui", "starting_soon_visible", False),
    "starting_soon_visible": ("ui", "starting_soon_visible", False),
    "nine_challenge_deaths": ("ui", "nine_challenge_deaths_panel_visible", True),
    "nine_challenge_deaths_panel_visible": ("ui", "nine_challenge_deaths_panel_visible", True),
}


def _hub(request: Request) -> HubRuntime:
    return request.app.state.hub


def _ok(data: dict[str, Any]) -> JSONResponse:
    return JSONResponse(status_code=200, content={"ok": True, "data": data})


def _err(status_code: int, message: str) -> JSONResponse:
    return JSONResponse(status_code=status_code, content={"ok": False, "error": message})


@router.get("/state")
async def get_streamdeck_state(request: Request) -> JSONResponse:
    hub = _hub(request)
    promos = await hub.promos.get_promo_state()
    s_state = await hub.settings_store.get_state()
    return _ok(
        {
            "spend_enabled": await hub.promos.get_spend_enabled(),
            "active_profile": s_state["active_profile"],
            "default_free_minutes": promos["default_free_minutes"],
            "active_promos": promos["active"],
            "double_points": promos["double_points"],
            "hero_name": await hub.hero_name.get_summary(),
            "connections": hub.get_connections_payload(),
        }
    )


@router.post("/promo/free")
async def promo_free(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    payload = body or {}
    cost_key = str(payload.get("cost_key") or "").strip()
    if not cost_key:
        return _err(400, "Missing required field 'cost_key'")
    raw_minutes = payload.get("minutes")
    minutes = int(raw_minutes) if raw_minutes is not None else None
    announce = bool(payload.get("announce", False))
    state = await hub.promos.activate_free_promo(cost_key, minutes=minutes)
    if announce:
        used_min = minutes if minutes is not None else state["default_free_minutes"]
        label = cost_key.replace("cost_per_monster.", "!spawn ").replace("cost_per_", "!")
        msg = f"FREE PROMO ({used_min} min): {label} is now FREE!"
        await hub.streamerbot_ws.send_chat_reply("both", msg)
        if payload.get("tts"):
            await hub.streamerbot_ws.send_tts_speak(msg, priority="normal")
    return _ok(state)


@router.post("/promo/duration")
async def promo_duration(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    payload = body or {}
    if "minutes" not in payload:
        return _err(400, "Missing required field 'minutes'")
    try:
        minutes = int(payload["minutes"])
    except (TypeError, ValueError):
        return _err(400, "Invalid 'minutes' integer")
    state = await hub.promos.set_default_free_minutes(minutes)
    return _ok(state)


@router.post("/promo/cancel-all")
async def promo_cancel_all(
    request: Request, _body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    state = await hub.promos.cancel_all_free_promos()
    return _ok(state)


@router.post("/spend/toggle")
async def spend_toggle(
    request: Request, _body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    res = await hub.promos.toggle_spend_enabled()
    return _ok(res)


@router.post("/spend/on")
async def spend_on(
    request: Request, _body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    res = await hub.promos.set_spend_enabled(True)
    return _ok(res)


@router.post("/spend/off")
async def spend_off(
    request: Request, _body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    res = await hub.promos.set_spend_enabled(False)
    return _ok(res)


@router.post("/profile/{name}")
async def switch_profile(
    name: str, request: Request, _body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    sync = await hub.settings_store.select_profile(name, source="streamdeck")
    if sync is None:
        return _err(404, f"Profile '{name}' not found")
    return _ok(sync)


@router.post("/companion/toggle")
async def companion_toggle(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    payload = body or {}
    raw_target = str(payload.get("target") or payload.get("key") or "").strip().lower()
    if not raw_target:
        return _err(400, "Missing required field 'target'")
    spec = COMPANION_TOGGLE_TARGETS.get(raw_target)
    if spec is None:
        allowed = ", ".join(sorted(k for k in COMPANION_TOGGLE_TARGETS if not k.endswith("_visible")))
        return _err(400, f"Unknown companion toggle target '{raw_target}' (expected {allowed})")
    section, setting_key, default_val = spec

    action = str(payload.get("action") or "toggle").strip().lower()
    s_state = await hub.settings_store.get_state()
    current_sec = s_state.get("settings", {}).get(section)
    current_val = (
        bool(current_sec.get(setting_key, default_val))
        if isinstance(current_sec, dict)
        else default_val
    )
    if action == "toggle":
        new_val = not current_val
    elif action in ("on", "true", "show", "enable"):
        new_val = True
    elif action in ("off", "false", "hide", "disable"):
        new_val = False
    else:
        return _err(400, f"Invalid action '{action}' (expected toggle|on|off)")

    sync = await hub.settings_store.update_settings(
        settings={section: {setting_key: new_val}},
        source="streamdeck",
        merge=True,
    )
    return _ok(
        {
            "target": raw_target,
            "section": section,
            "key": setting_key,
            "enabled": new_val,
            "profile_name": sync["profile_name"],
            "revision": sync["revision"],
        }
    )


@router.post("/double-points")
async def double_points(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    payload = body or {}
    action = str(payload.get("action") or "start").strip().lower()
    minutes = int(payload.get("minutes", 5) or 5)
    if action == "start":
        state = await hub.promos.start_double_points(minutes)
    elif action == "extend":
        state = await hub.promos.extend_double_points(max(1, minutes) * 60)
    elif action == "stop":
        state = await hub.promos.stop_double_points()
    else:
        return _err(400, f"Invalid double-points action '{action}' (expected start|extend|stop)")
    return _ok(state)


@router.post("/sfx")
async def trigger_sfx(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    payload = body or {}
    sound_id = str(payload.get("sound_id") or "").strip()
    if not sound_id:
        return _err(400, "Missing required field 'sound_id'")
    vol = float(payload.get("volume_scale", 1.0) or 1.0)
    force = bool(payload.get("force", False))
    await hub.companion_ws.broadcast(
        "play_sfx", {"sound_id": sound_id, "volume_scale": vol, "force": force}
    )
    return _ok({"sound_id": sound_id, "volume_scale": vol, "force": force})


@router.post("/hero-name/poll/start")
async def hero_name_poll_start(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    payload = body or {}
    count = int(payload.get("count", 4) or 4)
    duration_sec = int(payload.get("duration_sec", 60) or 60)
    title = str(payload.get("title") or "Name the hero")
    raw_platforms = payload.get("platforms")
    platforms = list(raw_platforms) if isinstance(raw_platforms, list) else None
    cp_per_vote = int(payload.get("channel_points_per_vote", 0) or 0)
    force = bool(payload.get("force", False))
    ok, data = await hub.hero_name.start_poll(
        count,
        duration_sec=duration_sec,
        title=title,
        platforms=platforms,
        trigger="streamdeck",
        channel_points_per_vote=cp_per_vote,
        force=force,
    )
    if not ok:
        return _err(400, str(data.get("error") or "Failed to start hero name poll"))
    return _ok(data)


@router.post("/hero-name/poll/finalize")
async def hero_name_poll_finalize(
    request: Request, _body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    ok, data = await hub.hero_name.finalize_poll(end_native=True, reason="streamdeck")
    if not ok:
        return _err(400, str(data.get("error") or "Failed to finalize hero name poll"))
    return _ok(data)


@router.post("/debug/give")
async def debug_give_item(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    payload = body or {}
    item = str(payload.get("item") or "").strip()
    if not item:
        return _err(400, "Missing required field 'item'")
    quantity = int(payload.get("quantity", 1) or 1)
    level = int(payload.get("level", 0) or 0)
    res = await hub.game_ws.send_command(
        "streamer_give_item", {"item": item, "quantity": quantity, "level": level}
    )
    if not res.get("success", False):
        return _err(503, str(res.get("error") or "Game command failed"))
    return _ok(res)


@router.post("/debug/{action}")
async def debug_action(
    action: str, request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    hub = _hub(request)
    act = action.strip().lower()
    game_cmd = DEBUG_ACTION_MAP.get(act)
    if not game_cmd:
        return _err(404, f"Unknown debug action '{action}'")
    payload = dict(body or {})
    res = await hub.game_ws.send_command(game_cmd, payload)
    if not res.get("success", False):
        return _err(503, str(res.get("error") or "Game command failed"))
    return _ok(res)
