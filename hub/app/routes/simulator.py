"""Offline Event Simulator endpoint (POST /api/debug/simulate) per WIRE_CONTRACT.md §6."""
from __future__ import annotations

from typing import Any, Optional

from fastapi import APIRouter, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from hub.app.event_bus import capture_dispatches, make_envelope
from hub.app.runtime import HubRuntime

router = APIRouter(prefix="/api/debug", tags=["simulator"])


class SimulateRequest(BaseModel):
    source: str
    event_type: str
    payload: dict[str, Any] = Field(default_factory=dict)
    mock_game_result: Optional[dict[str, Any]] = None


@router.post("/simulate")
async def simulate_event(req: SimulateRequest, request: Request) -> JSONResponse:
    hub: HubRuntime = request.app.state.hub
    source = req.source.strip().lower()
    ev_type = req.event_type.strip().lower()
    payload = dict(req.payload or {})

    with capture_dispatches(mock_game_result=req.mock_game_result) as cap:
        result: Any = None

        if source == "streamerbot":
            frame = make_envelope(ev_type, payload)
            result = await hub.streamerbot_ws.handle_inbound(frame)

        elif source == "casterlabs":
            if ev_type == "koi_statics":
                await hub.casterlabs_ws.handle_packet({"type": "KOI_STATICS", "data": payload})
                result = {"ok": True}
            elif ev_type in ("koi_chat", "koi_gift", "koi_donation", "koi_follow", "koi"):
                koi_data = dict(payload)
                if "event_type" not in koi_data:
                    if ev_type == "koi_chat":
                        koi_data["event_type"] = "CHAT"
                    elif ev_type in ("koi_gift", "koi_donation"):
                        koi_data["event_type"] = "DONATION"
                    elif ev_type == "koi_follow":
                        koi_data["event_type"] = "FOLLOW"
                # Default simulator convenience: if caller didn't specify platform, keep explicit or set TIKTOK when koi_chat/gift/follow
                if (
                    ev_type in ("koi_chat", "koi_gift", "koi_donation", "koi_follow")
                    and "platform" not in koi_data
                    and "streamer" not in koi_data
                    and not (isinstance(koi_data.get("sender"), dict) and "platform" in koi_data["sender"])
                ):
                    koi_data["streamer"] = {"platform": "TIKTOK"}
                result = await hub.casterlabs_ws.handle_koi_event(koi_data)
            else:
                return JSONResponse(
                    status_code=400,
                    content={"ok": False, "error": f"Unsupported casterlabs event_type '{ev_type}'"},
                )

        elif source == "game":
            if ev_type == "game_snapshot":
                await hub.game_ws.handle_inbound(payload)
                result = {"ok": True}
            elif ev_type in ("hero_died", "boss_slain", "ui_state", "ui_layout"):
                await hub.game_ws.handle_inbound({"type": ev_type, **payload})
                result = {"ok": True}
            else:
                return JSONResponse(
                    status_code=400,
                    content={"ok": False, "error": f"Unsupported game event_type '{ev_type}'"},
                )

        elif source == "obs":
            if ev_type == "obs_scene_changed":
                scene_name = str(payload.get("scene_name") or payload.get("sceneName") or "")
                await hub.obs_ws.handle_scene_changed(scene_name, obs_connected=bool(payload.get("obs_connected", True)))
                result = {"ok": True, "scene_name": scene_name}
            else:
                return JSONResponse(
                    status_code=400,
                    content={"ok": False, "error": f"Unsupported obs event_type '{ev_type}'"},
                )

        elif source == "streamdeck":
            if ev_type == "promo_free":
                result = await hub.promos.activate_free_promo(
                    str(payload.get("cost_key") or "cost_per_monster.rat"),
                    minutes=payload.get("minutes"),
                )
            elif ev_type == "spend_toggle":
                result = await hub.promos.toggle_spend_enabled()
            elif ev_type == "double_points":
                mins = int(payload.get("minutes", 5) or 5)
                result = await hub.promos.start_double_points(mins)
            elif ev_type == "sfx":
                await hub.companion_ws.broadcast(
                    "play_sfx",
                    {
                        "sound_id": str(payload.get("sound_id") or "fard"),
                        "volume_scale": float(payload.get("volume_scale", 1.0) or 1.0),
                        "force": bool(payload.get("force", False)),
                    },
                )
                result = {"ok": True}
            elif ev_type == "profile_select":
                result = await hub.settings_store.select_profile(
                    str(payload.get("profile_name") or "default"), source="streamdeck"
                )
            else:
                return JSONResponse(
                    status_code=400,
                    content={"ok": False, "error": f"Unsupported streamdeck event_type '{ev_type}'"},
                )

        else:
            return JSONResponse(
                status_code=400,
                content={
                    "ok": False,
                    "error": f"Unsupported source '{source}' (expected streamerbot|casterlabs|game|obs|streamdeck)",
                },
            )

    return JSONResponse(
        status_code=200,
        content={
            "ok": True,
            "result": result,
            "dispatched": {
                "companion_messages": cap.companion_messages,
                "streamerbot_messages": cap.streamerbot_messages,
                "game_commands": cap.game_commands,
            },
        },
    )
