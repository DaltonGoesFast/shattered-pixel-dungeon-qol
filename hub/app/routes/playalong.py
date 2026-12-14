"""Play Along installed-client REST endpoints (/api/playalong/*)."""
from __future__ import annotations

from typing import Any, Optional

from fastapi import APIRouter, Body, Query, Request

router = APIRouter(prefix="/api/playalong", tags=["playalong"])


def _hub(request: Request):
    return request.app.state.hub


@router.get("/client-state")
async def playalong_client_state(
    request: Request,
    token: str = Query(default=""),
    depth: Optional[int] = Query(default=None),
) -> dict[str, Any]:
    return await _hub(request).playalong.build_client_state(
        token=token.strip(),
        depth_override=depth,
    )


@router.post("/link-request")
async def playalong_link_request(
    request: Request,
    body: dict[str, Any] = Body(default={}),
) -> dict[str, Any]:
    token = str(body.get("token") or "").strip()
    return await _hub(request).playalong.create_link_code(token)


@router.post("/client-command")
async def playalong_client_command(
    request: Request,
    body: dict[str, Any] = Body(default={}),
) -> dict[str, Any]:
    token = str(body.get("token") or "").strip()
    raw_msg = str(body.get("rawMessage") or body.get("command") or "").strip()
    return await _hub(request).playalong.execute_client_command(
        token=token,
        raw_message=raw_msg,
    )


@router.post("/milestone-reward")
async def playalong_milestone_reward(
    request: Request,
    body: dict[str, Any] = Body(default={}),
) -> dict[str, Any]:
    return await _hub(request).playalong.award_milestone(
        session_id=str(body.get("sessionId") or ""),
        token=str(body.get("token") or ""),
        fallback_username=str(body.get("username") or ""),
        milestone=str(body.get("milestone") or ""),
    )


@router.post("/kill-exp-reward")
async def playalong_kill_exp_reward(
    request: Request,
    body: dict[str, Any] = Body(default={}),
) -> dict[str, Any]:
    try:
        exp = int(body.get("exp") or 0)
    except (TypeError, ValueError):
        exp = 0
    try:
        depth = int(body.get("depth") or 0)
    except (TypeError, ValueError):
        depth = 0
    return await _hub(request).playalong.award_kill_exp(
        session_id=str(body.get("sessionId") or ""),
        token=str(body.get("token") or ""),
        fallback_username=str(body.get("username") or ""),
        exp=exp,
        depth=depth,
    )


@router.get("/linked-clients")
async def playalong_linked_clients(request: Request) -> dict[str, Any]:
    clients = await _hub(request).playalong.list_linked_clients()
    return {"ok": True, "clients": clients}


@router.delete("/linked-clients/{target:path}")
async def playalong_unlink_client(request: Request, target: str) -> dict[str, Any]:
    removed = await _hub(request).playalong.unlink_client(target)
    return {"ok": True, "removed": removed}
