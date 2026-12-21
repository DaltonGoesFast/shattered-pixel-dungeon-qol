"""Chat Overlay page, config/test REST APIs, and TikTok Live control endpoints."""
from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Body, Request
from fastapi.responses import FileResponse, JSONResponse

from hub.app.config import WEB_ROOT
from hub.app.runtime import HubRuntime

router = APIRouter(tags=["chat_overlay"])


def _hub(request: Request) -> HubRuntime:
    return request.app.state.hub


@router.get("/chat-overlay")
async def chat_overlay_page() -> FileResponse:
    return FileResponse(str(WEB_ROOT / "chat_overlay.html"))


@router.get("/api/admin/chat-overlay")
async def get_chat_overlay_state(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    return {
        "ok": True,
        "config": await hub.chat_overlay.get_config(),
        "crowns": hub.chat_overlay.get_crowns(),
        "yt_emotes": list(hub.chat_overlay.yt_emotes),
        "yt_badges": list(hub.chat_overlay.yt_badges),
        "tiktok": hub.tiktok_live.get_status(),
        "urls": hub.chat_overlay.get_urls(host=hub.settings.host, port=hub.settings.port),
    }


@router.put("/api/admin/chat-overlay")
async def update_chat_overlay_config(
    request: Request, body: dict[str, Any] = Body(...)
) -> dict[str, Any]:
    hub = _hub(request)
    patch = body.get("config") if isinstance(body.get("config"), dict) else body
    cfg = await hub.chat_overlay.update_config(patch)
    return {"ok": True, "config": cfg}


@router.post("/api/admin/chat-overlay/reset")
async def reset_chat_overlay_config(request: Request) -> dict[str, Any]:
    cfg = await _hub(request).chat_overlay.reset_config()
    return {"ok": True, "config": cfg}


@router.post("/api/admin/chat-overlay/test")
async def test_chat_overlay_event(
    request: Request, body: dict[str, Any] = Body(...)
) -> JSONResponse:
    hub = _hub(request)
    kind = str(body.get("kind") or "chat").strip().lower()
    platform = body.get("platform")
    command_name = body.get("command_name")
    try:
        emitted = await hub.chat_overlay.publish_test_event(
            kind,
            platform=str(platform) if platform else None,
            command_name=str(command_name) if command_name else None,
        )
    except ValueError as exc:
        return JSONResponse(status_code=400, content={"ok": False, "error": str(exc)})
    return JSONResponse(status_code=200, content={"ok": True, "emitted": emitted})


@router.post("/api/admin/chat-overlay/clear")
async def clear_chat_overlay(request: Request) -> dict[str, Any]:
    await _hub(request).chat_overlay.clear_chat()
    return {"ok": True}


# --- TikTok Live bridge controls ---

@router.post("/api/admin/tiktok/connect")
async def tiktok_connect(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    res = await hub.tiktok_live.connect_now()
    return {"ok": True, "result": res, "tiktok": hub.tiktok_live.get_status()}


@router.post("/api/admin/tiktok/disconnect")
async def tiktok_disconnect(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    res = await hub.tiktok_live.disconnect_now()
    return {"ok": True, "result": res, "tiktok": hub.tiktok_live.get_status()}


@router.post("/api/admin/tiktok/auto-connect")
async def tiktok_auto_connect(
    request: Request, body: dict[str, Any] = Body(...)
) -> dict[str, Any]:
    hub = _hub(request)
    enabled = bool(body.get("enabled", True))
    hub.tiktok_live.set_auto_connect(enabled)
    return {"ok": True, "tiktok": hub.tiktok_live.get_status()}
