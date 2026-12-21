"""Admin REST APIs (/api/admin/*) powering the /points-config UI & Live Event Inspector."""
from __future__ import annotations

import csv
import io
import re
import time
from typing import Any, Optional

from fastapi import APIRouter, Body, Query, Request
from fastapi.responses import JSONResponse, Response

from hub.app.db import DEFAULT_OBS_INV_LAYOUT, DEFAULT_OBS_UI_ACTIONS
from hub.app.runtime import HubRuntime

router = APIRouter(prefix="/api/admin", tags=["admin"])

ALLOWED_DEBUG_ACTIONS: frozenset[str] = frozenset({
    "streamer_heal_all",
    "streamer_identify_all",
    "streamer_reveal_map",
    "streamer_goto_stairs_down",
    "streamer_goto_stairs_up",
    "streamer_give_bags",
    "streamer_catchup_test",
    "streamer_catchup_apply_goo",
    "streamer_catchup_apply_tengu",
    "streamer_catchup_apply_dm300",
    "streamer_catchup_apply_king",
})

_CATCHUP_TOKEN_RE = re.compile(
    r"^\s*([A-Za-z][A-Za-z0-9 _'\-]*?)(?:\s*\+(\d+))?(?:\s*[xX](\d+))?\s*$"
)
_CATCHUP_TRAILING_BAD_X_RE = re.compile(r"(?:^|\s)[xX](?:-\d*)?$")
_CATCHUP_NEG_X_RE = re.compile(r"[xX]-\d+")


def _hub(request: Request) -> HubRuntime:
    return request.app.state.hub


def _debug_response(res: dict[str, Any]) -> JSONResponse:
    if res.get("success", False):
        payload: dict[str, Any] = {"ok": True, "result": res}
        for k, v in res.items():
            if k != "ok" and k not in payload:
                payload[k] = v
        return JSONResponse(status_code=200, content=payload)
    err_msg = str(res.get("error") or "Game command failed")
    low = err_msg.lower()
    status = 503 if ("not connected" in low or "timed out" in low or "disconnected" in low) else 400
    return JSONResponse(status_code=status, content={"ok": False, "error": err_msg, "result": res})


def _validate_catchup_item_list(field_label: str, raw: Any) -> tuple[int, list[str]]:
    if raw is None:
        return 0, []
    text = str(raw).replace("\r\n", "\n").replace("\r", "\n")
    if not text.strip():
        return 0, []
    tokens = re.split(r"[,\n]", text)
    parsed = 0
    errors: list[str] = []
    for idx, raw_tok in enumerate(tokens, 1):
        tok = raw_tok.strip()
        if not tok:
            errors.append(f"{field_label}: empty token at position {idx}")
            continue
        if _CATCHUP_NEG_X_RE.search(tok) or _CATCHUP_TRAILING_BAD_X_RE.search(tok):
            errors.append(f"{field_label}: malformed token '{tok}' (expected name[+N][xM])")
            continue
        m = _CATCHUP_TOKEN_RE.match(tok)
        if not m:
            errors.append(f"{field_label}: malformed token '{tok}' (expected name[+N][xM])")
            continue
        name = m.group(1).strip()
        lvl_str = m.group(2)
        qty_str = m.group(3)
        if not name:
            errors.append(f"{field_label}: missing item name in '{tok}'")
            continue
        if lvl_str is not None and re.search(r"[xX]\d+$", name):
            errors.append(f"{field_label}: malformed token '{tok}' (put +N before xM)")
            continue
        tok_ok = True
        if lvl_str is not None:
            lvl = int(lvl_str)
            if lvl > 5:
                errors.append(f"{field_label}: '{tok}' upgrade +{lvl} exceeds max +5")
                tok_ok = False
        if qty_str is not None:
            qty = int(qty_str)
            if qty < 1 or qty > 20:
                errors.append(f"{field_label}: '{tok}' quantity x{qty} must be between x1 and x20")
                tok_ok = False
        if tok_ok:
            parsed += 1
    return parsed, errors


@router.get("/state")
async def admin_state(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    sync = await hub.build_state_sync()
    sync["economy_config"] = await hub.db.get_economy_config()
    sync["obs_rules"] = {
        "inv_layout": await hub.db.get_obs_rule("inv_layout", DEFAULT_OBS_INV_LAYOUT),
        "ui_actions": await hub.db.get_obs_rule("ui_actions", DEFAULT_OBS_UI_ACTIONS),
    }
    sync["companion_clients"] = hub.companion_ws.client_count
    sync["death_cost"] = await hub.economy.get_death_cost_state()
    sync["session"] = await hub.economy.get_session_state()
    sync["spawn_cost_preview"] = await hub.economy.get_spawn_cost_preview()
    sync["bestiary_config"] = await hub.bestiary.get_config()
    sync["earnings_events"] = await hub.earnings.list_events()
    sync["viewer_undo_meta"] = await hub.db.get_viewer_undo_meta()
    sync["custom_poll"] = await hub.polls.get_state()
    sync["tiktok"] = hub.tiktok_live.get_status()
    sync["chat_overlay_urls"] = hub.chat_overlay.get_urls(
        host=hub.settings.host, port=hub.settings.port
    )
    return sync


# --- Economy Config ---

@router.get("/economy")
async def get_economy(request: Request) -> dict[str, Any]:
    return await _hub(request).db.get_economy_config()


@router.put("/economy")
async def update_economy(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    hub = _hub(request)
    econ_updates = dict(body)
    promos_state = None
    if "default_free_minutes" in econ_updates:
        raw_dfm = econ_updates.pop("default_free_minutes")
        if raw_dfm is not None:
            promos_state = await hub.promos.set_default_free_minutes(int(raw_dfm))
    updated = (
        await hub.db.update_economy_config(econ_updates)
        if econ_updates
        else await hub.db.get_economy_config()
    )
    # Push spawn_scale / catchup updates to Game WS if connected
    if "spawn_scale" in body and hub.game_ws.connected:
        await hub.game_ws.send_command("spawn_scale_config", dict(body["spawn_scale"]))
    if "play_along_catchup" in body and hub.game_ws.connected:
        await hub.game_ws.send_command(
            "play_along_catchup_config", {"play_along_catchup": body["play_along_catchup"]}
        )
    resp: dict[str, Any] = {"ok": True, "economy_config": updated}
    if promos_state is not None:
        resp["promos"] = promos_state
    return resp


@router.post("/economy/death-cost/reset")
async def reset_death_cost(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    dc = await hub.economy.reset_death_cost()
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="death_cost_reset",
        summary="Reset death cost inflation counter",
        payload=dc,
    )
    return {"ok": True, "death_cost": dc}


# --- Viewers / Points ---

@router.get("/viewers")
async def list_viewers(
    request: Request,
    search: str = Query(default=""),
    platform: str = Query(default=""),
    limit: int = Query(default=500, ge=1, le=1000),
    offset: int = Query(default=0, ge=0),
) -> dict[str, Any]:
    rows = await _hub(request).db.list_viewers(
        search=search, platform=platform, limit=limit, offset=offset
    )
    return {"viewers": rows, "count": len(rows)}


@router.post("/viewers/adjust")
async def adjust_viewer_points(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    username = str(body.get("username") or "").strip()
    platform = str(body.get("platform") or "twitch").strip().lower()
    if not username:
        return JSONResponse(status_code=400, content={"ok": False, "error": "username is required"})
    viewer = await hub.db.get_or_create_viewer(platform, username)
    if "chat_points" in body and body["chat_points"] is not None:
        viewer["chat_points"] = max(0, int(body["chat_points"]))
    if "donor_points" in body and body["donor_points"] is not None:
        viewer["donor_points"] = max(0, int(body["donor_points"]))
    if "chat_delta" in body and body["chat_delta"] is not None:
        viewer["chat_points"] = max(0, int(viewer["chat_points"]) + int(body["chat_delta"]))
    if "donor_delta" in body and body["donor_delta"] is not None:
        viewer["donor_points"] = max(0, int(viewer["donor_points"]) + int(body["donor_delta"]))
    await hub.db.upsert_viewer(viewer)
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="viewer_adjust",
        platform=platform,
        username=username,
        summary=f"Adjusted {username}: chat={viewer['chat_points']} donor={viewer['donor_points']}",
        payload=body,
    )
    return JSONResponse(status_code=200, content={"ok": True, "viewer": viewer})


@router.post("/viewers/chat-to-donor")
async def viewers_chat_to_donor(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    try:
        percent = int(body.get("percent"))
    except (TypeError, ValueError):
        return JSONResponse(status_code=400, content={"ok": False, "error": "percent must be an integer 0-100"})
    if percent < 0 or percent > 100:
        return JSONResponse(status_code=400, content={"ok": False, "error": "percent must be 0-100"})

    raw_targets = body.get("targets")
    target_pairs: set[tuple[str, str]] = set()
    target_any_plat: set[str] = set()
    has_targets = isinstance(raw_targets, list) and len(raw_targets) > 0
    if has_targets:
        for t in raw_targets:
            if not isinstance(t, dict):
                continue
            ulow = str(t.get("username") or t.get("username_lower") or "").strip().lower().lstrip("@")
            plat = str(t.get("platform") or "").strip().lower()
            if not ulow:
                continue
            if plat:
                target_pairs.add((plat, ulow))
            else:
                target_any_plat.add(ulow)

    undo_meta = await hub.db.save_viewer_undo_snapshot(f"chat-to-donor ({percent}%)")
    all_rows = await hub.db.all_viewers()
    affected = 0
    converted_total = 0
    for v in all_rows:
        if has_targets:
            key_pair = (str(v["platform"]).lower(), str(v["username_lower"]).lower())
            if key_pair not in target_pairs and str(v["username_lower"]).lower() not in target_any_plat:
                continue
        chat = int(v["chat_points"])
        move = (chat * percent) // 100
        if move > 0:
            v["chat_points"] = chat - move
            v["donor_points"] = int(v["donor_points"]) + move
            await hub.db.upsert_viewer(v)
            affected += 1
            converted_total += move

    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="chat_to_donor",
        summary=f"Converted {percent}% chat->donor for {affected} viewers ({converted_total} pts)",
        payload={"percent": percent, "affected": affected, "converted_total": converted_total},
    )
    return JSONResponse(
        status_code=200,
        content={
            "ok": True,
            "affected": affected,
            "converted_total": converted_total,
            "viewer_undo_meta": undo_meta,
        },
    )


@router.post("/viewers/undo")
async def viewers_undo(request: Request) -> JSONResponse:
    hub = _hub(request)
    ok, restored_count, label = await hub.db.restore_viewer_undo_snapshot()
    if not ok:
        return JSONResponse(status_code=400, content={"ok": False, "error": "No undo snapshot available"})
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="viewers_undo",
        summary=f"Restored {restored_count} viewers (undo: {label})",
        payload={"restored_count": restored_count, "label": label},
    )
    return JSONResponse(
        status_code=200,
        content={
            "ok": True,
            "restored_count": restored_count,
            "label": label,
            "viewer_undo_meta": await hub.db.get_viewer_undo_meta(),
        },
    )


@router.post("/viewers/clear-chat")
async def viewers_clear_chat(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    undo_meta = await hub.db.save_viewer_undo_snapshot("clear-chat")
    affected = await hub.db.clear_all_chat_points()
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="viewers_clear_chat",
        summary=f"Cleared chat points for {affected} viewers",
        payload={"affected": affected},
    )
    return {"ok": True, "affected": affected, "viewer_undo_meta": undo_meta}


@router.post("/viewers/clear-donor")
async def viewers_clear_donor(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    undo_meta = await hub.db.save_viewer_undo_snapshot("clear-donor")
    affected = await hub.db.clear_all_donor_points()
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="viewers_clear_donor",
        summary=f"Cleared donor points for {affected} viewers",
        payload={"affected": affected},
    )
    return {"ok": True, "affected": affected, "viewer_undo_meta": undo_meta}


@router.post("/viewers/prune")
async def viewers_prune(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    try:
        inactive_days = int(body.get("inactive_days", 0))
        donor_below = int(body.get("donor_below", 0))
    except (TypeError, ValueError):
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "inactive_days and donor_below must be integers"}
        )
    if inactive_days < 0 or donor_below < 0:
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "inactive_days and donor_below must be >= 0"}
        )
    raw_max_chat = body.get("max_chat_only")
    max_chat_only: Optional[int] = None
    if raw_max_chat is not None and raw_max_chat != "":
        try:
            max_chat_only = int(raw_max_chat)
        except (TypeError, ValueError):
            return JSONResponse(
                status_code=400, content={"ok": False, "error": "max_chat_only must be an integer"}
            )
        if max_chat_only < 0:
            return JSONResponse(
                status_code=400, content={"ok": False, "error": "max_chat_only must be >= 0"}
            )

    undo_meta = await hub.db.save_viewer_undo_snapshot("prune")
    removed = await hub.db.prune_viewers(
        inactive_days=inactive_days,
        donor_below=donor_below,
        max_chat_only=max_chat_only,
    )
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="viewers_prune",
        summary=f"Pruned {removed} viewers (inactive>={inactive_days}d, donor<{donor_below})",
        payload={
            "inactive_days": inactive_days,
            "donor_below": donor_below,
            "max_chat_only": max_chat_only,
            "removed": removed,
        },
    )
    return JSONResponse(
        status_code=200,
        content={"ok": True, "removed": removed, "viewer_undo_meta": undo_meta},
    )


@router.get("/viewers/export-csv")
async def viewers_export_csv(request: Request) -> Response:
    hub = _hub(request)
    rows = await hub.db.all_viewers()
    rows.sort(
        key=lambda r: (
            -(int(r.get("chat_points", 0)) + int(r.get("donor_points", 0))),
            str(r.get("username_lower", "")),
            str(r.get("platform", "")),
        )
    )
    buf = io.StringIO()
    writer = csv.writer(buf, lineterminator="\n")
    writer.writerow([
        "platform",
        "username",
        "chat_points",
        "donor_points",
        "last_activity_ts",
        "total_summons",
        "sprint_xp",
    ])
    for r in rows:
        writer.writerow([
            r.get("platform", "twitch"),
            r.get("username", r.get("username_lower", "")),
            int(r.get("chat_points", 0)),
            int(r.get("donor_points", 0)),
            int(r.get("last_activity_ts", 0)),
            int(r.get("total_summons", 0)),
            int(r.get("sprint_xp", 0)),
        ])
    return Response(
        content=buf.getvalue(),
        media_type="text/csv; charset=utf-8",
        headers={"Content-Disposition": 'attachment; filename="viewers_export.csv"'},
    )


@router.post("/viewers/import-csv")
async def viewers_import_csv(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    csv_text = body.get("csv_text")
    if not isinstance(csv_text, str) or not csv_text.strip():
        return JSONResponse(status_code=400, content={"ok": False, "error": "csv_text is required"})
    mode = str(body.get("mode") or "merge").strip().lower()
    if mode not in ("merge", "replace"):
        return JSONResponse(status_code=400, content={"ok": False, "error": "mode must be 'merge' or 'replace'"})

    cleaned = csv_text.lstrip("\ufeff").strip()
    reader = csv.DictReader(io.StringIO(cleaned))
    if not reader.fieldnames:
        return JSONResponse(status_code=400, content={"ok": False, "error": "CSV header row is missing"})
    norm_fields = [f.strip().lower() for f in reader.fieldnames if f]
    if "username" not in norm_fields:
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "CSV must include a 'username' column"}
        )

    parsed_rows: list[dict[str, Any]] = []
    for line_no, raw_row in enumerate(reader, start=2):
        row = {(k or "").strip().lower(): (v or "").strip() for k, v in raw_row.items() if k is not None}
        username = row.get("username", "").lstrip("@")
        if not username:
            continue
        platform = (row.get("platform") or "twitch").strip().lower() or "twitch"
        try:
            chat_points = max(0, int(row["chat_points"])) if row.get("chat_points") else 0
            donor_points = max(0, int(row["donor_points"])) if row.get("donor_points") else 0
            last_activity_ts = max(0, int(row["last_activity_ts"])) if row.get("last_activity_ts") else 0
            total_summons = max(0, int(row["total_summons"])) if row.get("total_summons") else 0
            sprint_xp = max(0, int(row["sprint_xp"])) if row.get("sprint_xp") else 0
            heat_xp = max(0, int(row["heat_xp"])) if row.get("heat_xp") else None
        except ValueError:
            return JSONResponse(
                status_code=400,
                content={"ok": False, "error": f"Invalid integer value on CSV line {line_no}"},
            )
        parsed_rows.append({
            "platform": platform,
            "username_lower": username.lower(),
            "username": username,
            "chat_points": chat_points,
            "donor_points": donor_points,
            "last_activity_ts": last_activity_ts,
            "total_summons": total_summons,
            "sprint_xp": sprint_xp,
            "heat_xp": heat_xp,
            "role": row.get("role") if "role" in row else None,
        })

    undo_meta = await hub.db.save_viewer_undo_snapshot(f"import-csv ({mode})")
    if mode == "replace":
        to_insert = [
            {
                **r,
                "heat_xp": int(r["heat_xp"] or 0),
                "role": str(r["role"] or ""),
            }
            for r in parsed_rows
        ]
        imported = await hub.db.replace_all_viewers(to_insert)
    else:
        imported = 0
        for r in parsed_rows:
            existing = await hub.db.get_viewer(r["platform"], r["username"])
            merged = {
                "platform": r["platform"],
                "username_lower": r["username_lower"],
                "username": r["username"],
                "chat_points": r["chat_points"],
                "donor_points": r["donor_points"],
                "last_activity_ts": r["last_activity_ts"],
                "total_summons": r["total_summons"],
                "sprint_xp": r["sprint_xp"],
                "heat_xp": (
                    int(r["heat_xp"])
                    if r["heat_xp"] is not None
                    else int((existing or {}).get("heat_xp", 0))
                ),
                "role": (
                    str(r["role"])
                    if r["role"] is not None
                    else str((existing or {}).get("role", ""))
                ),
            }
            await hub.db.upsert_viewer(merged)
            imported += 1

    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="viewers_import_csv",
        summary=f"Imported {imported} viewers via CSV (mode={mode})",
        payload={"imported": imported, "mode": mode},
    )
    return JSONResponse(
        status_code=200,
        content={
            "ok": True,
            "imported": imported,
            "mode": mode,
            "viewer_undo_meta": undo_meta,
        },
    )


@router.post("/viewers/cpr-convert")
async def viewers_cpr_convert(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    username = str(body.get("username") or "").strip().lstrip("@")
    if not username:
        return JSONResponse(status_code=400, content={"ok": False, "error": "username is required"})
    try:
        channel_points = int(body.get("channel_points") or 0)
        raw_donor = body.get("donor_points")
        donor_points = int(raw_donor) if (raw_donor is not None and raw_donor != "") else 0
    except (TypeError, ValueError):
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "channel_points and donor_points must be integers"}
        )
    if donor_points <= 0:
        donor_points = max(0, channel_points) // 20
    if donor_points <= 0:
        return JSONResponse(
            status_code=400,
            content={"ok": False, "error": "donor_points must be > 0 (or channel_points >= 20)"},
        )

    raw_plat = str(body.get("platform") or "").strip().lower()
    if raw_plat:
        plat = raw_plat
    else:
        existing = await hub.db.find_viewer_any_platform(username)
        plat = str(existing["platform"]) if existing else "twitch"

    viewer = await hub.db.get_or_create_viewer(plat, username)
    viewer["donor_points"] = int(viewer["donor_points"]) + donor_points
    viewer["last_activity_ts"] = int(time.time())
    await hub.db.upsert_viewer(viewer)
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="cpr_convert",
        platform=plat,
        username=viewer["username"],
        summary=f"CPR convert {viewer['username']}: {channel_points} CP -> +{donor_points} donor pts",
        payload={"channel_points": channel_points, "donor_added": donor_points},
    )
    return JSONResponse(
        status_code=200,
        content={"ok": True, "donor_added": donor_points, "viewer": viewer},
    )


@router.delete("/viewers/{platform}/{username}")
async def delete_viewer(platform: str, username: str, request: Request) -> dict[str, Any]:
    deleted = await _hub(request).db.delete_viewer(platform, username)
    return {"ok": deleted}


# --- Activity Feed & Refund ---

@router.get("/activity")
async def get_activity(
    request: Request,
    kind: str = Query(default="all"),
    search: str = Query(default=""),
    limit: int = Query(default=100, ge=1, le=500),
) -> dict[str, Any]:
    rows = await _hub(request).db.list_activity(kind=kind, search=search, limit=limit)
    events: list[dict[str, Any]] = []
    for r in rows:
        p = r.get("payload") if isinstance(r.get("payload"), dict) else {}
        events.append({
            "id": int(r["id"]),
            "ts": int(r["ts"]),
            "kind": str(r["category"]),
            "category": str(r["category"]),
            "event_type": str(r["event_type"]),
            "platform": str(r["platform"]),
            "username": str(r["username"]),
            "command": str(p.get("command") or str(r["event_type"]).lstrip("!")),
            "monster": p.get("monster"),
            "cost": int(p.get("cost", 0) or 0),
            "chat_used": int(p.get("chat_used", 0) or 0),
            "donor_used": int(p.get("donor_used", 0) or 0),
            "refunded": bool(p.get("refunded", False)),
            "summary": str(r["summary"]),
        })
    return {"events": events}


@router.post("/activity/{audit_id}/refund")
async def refund_activity(audit_id: int, request: Request) -> JSONResponse:
    hub = _hub(request)
    entry = await hub.db.get_audit_entry(audit_id)
    if entry is None:
        return JSONResponse(
            status_code=404, content={"ok": False, "error": f"Activity entry {audit_id} not found"}
        )
    payload = dict(entry.get("payload") or {})
    if payload.get("refunded"):
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "Activity entry has already been refunded"}
        )
    chat_used = max(0, int(payload.get("chat_used", 0) or 0))
    donor_used = max(0, int(payload.get("donor_used", 0) or 0))
    cost = max(0, int(payload.get("cost", 0) or 0))
    if chat_used == 0 and donor_used == 0 and cost > 0:
        chat_used = cost
    if chat_used == 0 and donor_used == 0:
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "Activity entry has no points to refund"}
        )
    username = str(entry.get("username") or "").strip()
    platform = str(entry.get("platform") or "twitch").strip().lower() or "twitch"
    if not username:
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "Activity entry has no username"}
        )

    viewer = await hub.db.get_or_create_viewer(platform, username)
    viewer["chat_points"] = int(viewer["chat_points"]) + chat_used
    viewer["donor_points"] = int(viewer["donor_points"]) + donor_used
    await hub.db.upsert_viewer(viewer)

    payload["refunded"] = True
    payload["refunded_ts"] = int(time.time())
    await hub.db.update_audit_payload(audit_id, payload)
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="activity_refund",
        platform=platform,
        username=viewer["username"],
        summary=f"Refunded audit #{audit_id} to {viewer['username']} (+{chat_used} chat, +{donor_used} donor)",
        payload={"audit_id": audit_id, "refunded_chat": chat_used, "refunded_donor": donor_used},
    )
    return JSONResponse(
        status_code=200,
        content={
            "ok": True,
            "audit_id": audit_id,
            "refunded_chat": chat_used,
            "refunded_donor": donor_used,
            "viewer": viewer,
        },
    )


# --- Session Lifecycle ---

@router.get("/session")
async def get_session(request: Request) -> dict[str, Any]:
    return {"ok": True, "session": await _hub(request).economy.get_session_state()}


@router.post("/session/start")
async def session_start(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    await hub.economy.handle_stream_lifecycle({"state": "online"})
    return {"ok": True, "session": await hub.economy.get_session_state()}


@router.post("/session/schedule-end")
async def session_schedule_end(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    await hub.economy.handle_stream_lifecycle({"state": "offline"})
    return {"ok": True, "session": await hub.economy.get_session_state()}


@router.post("/session/force-end")
async def session_force_end(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    undo_meta = await hub.db.save_viewer_undo_snapshot("session-force-end")
    result = await hub.economy.execute_session_end_autobank()
    await hub.db.append_audit(
        category="admin",
        source="admin_ui",
        event_type="session_force_end",
        summary=f"Force-ended session: autobanked {result.get('users_affected', 0)} viewers",
        payload=result,
    )
    return {
        "ok": True,
        "result": result,
        "session": await hub.economy.get_session_state(),
        "viewer_undo_meta": undo_meta,
    }


@router.post("/session/clear-flag")
async def session_clear_flag(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    flag = str(body.get("flag") or "").strip()
    username = str(body.get("username") or "").strip()
    if flag not in ("fard_used", "first_words"):
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "flag must be 'fard_used' or 'first_words'"}
        )
    if not username:
        return JSONResponse(status_code=400, content={"ok": False, "error": "username is required"})
    removed, sess = await hub.economy.clear_session_flag(flag, username)
    return JSONResponse(status_code=200, content={"ok": True, "removed": removed, "session": sess})


# --- Promos & Spend Toggle ---

@router.get("/promos")
async def get_promos(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    return {
        "promos": await hub.promos.get_promo_state(),
        "spend_enabled": await hub.promos.get_spend_enabled(),
    }


@router.post("/promos/free")
async def activate_promo(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    cost_key = str(body.get("cost_key") or "").strip()
    if not cost_key:
        return JSONResponse(status_code=400, content={"ok": False, "error": "cost_key required"})
    minutes = int(body["minutes"]) if body.get("minutes") is not None else None
    state = await _hub(request).promos.activate_free_promo(cost_key, minutes=minutes)
    return JSONResponse(status_code=200, content={"ok": True, "promos": state})


@router.delete("/promos/free/{cost_key:path}")
async def cancel_promo(cost_key: str, request: Request) -> dict[str, Any]:
    state = await _hub(request).promos.cancel_free_promo(cost_key)
    return {"ok": True, "promos": state}


@router.post("/promos/cancel-all")
async def cancel_all_promos(request: Request) -> dict[str, Any]:
    state = await _hub(request).promos.cancel_all_free_promos()
    return {"ok": True, "promos": state}


@router.post("/promos/double-points")
async def admin_double_points(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    hub = _hub(request)
    action = str(body.get("action") or "start").strip().lower()
    minutes = int(body.get("minutes", 5) or 5)
    if action == "stop":
        state = await hub.promos.stop_double_points()
    elif action == "extend":
        state = await hub.promos.extend_double_points(max(1, minutes) * 60)
    else:
        state = await hub.promos.start_double_points(minutes)
    return {"ok": True, "promos": state}


@router.post("/spend")
async def admin_set_spend(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    hub = _hub(request)
    if "enabled" in body:
        res = await hub.promos.set_spend_enabled(bool(body["enabled"]))
    else:
        res = await hub.promos.toggle_spend_enabled()
    return {"ok": True, **res}


# --- Earnings ---

@router.get("/earnings")
async def get_earnings(request: Request, month: Optional[str] = Query(default=None)) -> dict[str, Any]:
    hub = _hub(request)
    return {
        "earnings": await hub.earnings.get_snapshot(month=month),
        "config": await hub.earnings.get_config(),
        "events": await hub.earnings.list_events(month=month),
    }


@router.put("/earnings/config")
async def update_earnings_config(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    snap = await _hub(request).earnings.update_config(body)
    return {"ok": True, "earnings": snap}


@router.put("/earnings/progress")
async def set_earnings_progress(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    raw_total = body.get("total_cents")
    if raw_total is None or isinstance(raw_total, bool):
        return JSONResponse(status_code=400, content={"ok": False, "error": "total_cents is required"})
    try:
        total_cents = int(raw_total)
    except (TypeError, ValueError):
        return JSONResponse(status_code=400, content={"ok": False, "error": "total_cents must be an integer"})
    try:
        snap = await hub.earnings.set_progress(
            total_cents,
            month=body.get("month"),
            note=str(body.get("note") or "Ad revenue / manual adjustment"),
        )
    except ValueError as exc:
        return JSONResponse(status_code=400, content={"ok": False, "error": str(exc)})
    return JSONResponse(
        status_code=200,
        content={
            "ok": True,
            "earnings": snap,
            "events": await hub.earnings.list_events(month=snap["month"]),
        },
    )


@router.delete("/earnings/events/{event_row_id}")
async def delete_earnings_event(event_row_id: int, request: Request) -> JSONResponse:
    res = await _hub(request).earnings.delete_event(event_row_id)
    if res is None:
        return JSONResponse(status_code=404, content={"ok": False, "error": "Earnings event not found"})
    return JSONResponse(status_code=200, content={"ok": True, **res})


@router.post("/earnings/manual")
async def add_manual_earning(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    snap = await _hub(request).earnings.handle_companion_action({"action": "add_manual", **body})
    return {"ok": True, "earnings": snap}


@router.post("/earnings/reset")
async def reset_earnings_month(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> dict[str, Any]:
    snap = await _hub(request).earnings.handle_companion_action(
        {"action": "reset_month", **(body or {})}
    )
    return {"ok": True, "earnings": snap}


# --- Bestiary ---

@router.get("/bestiary")
async def get_bestiary(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    return {
        "bestiary": await hub.bestiary.get_hud_payload(),
        "config": await hub.bestiary.get_config(),
    }


@router.put("/bestiary/config")
async def update_bestiary_config(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    cfg, hud = await _hub(request).bestiary.update_config(body)
    return {"ok": True, "config": cfg, "bestiary": hud}


@router.post("/bestiary/reset")
async def reset_bestiary(request: Request) -> dict[str, Any]:
    hud = await _hub(request).bestiary.reset_session()
    return {"ok": True, "bestiary": hud}


# --- Play Along ---

@router.get("/play-along/linked")
async def get_play_along_linked(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    snap = hub.game_ws.snapshot or {}
    clients = snap.get("play_along_clients")
    if not isinstance(clients, list):
        counter_val = await hub.db.get_counter("play_along_linked")
        clients = counter_val if isinstance(counter_val, list) else []
    return {"ok": True, "clients": clients}


@router.post("/play-along/catchup/validate")
async def validate_play_along_catchup(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    total_parsed = 0
    errors: list[str] = []

    p_all, e_all = _validate_catchup_item_list("all_regions", body.get("all_regions_bonus_items"))
    total_parsed += p_all
    errors.extend(e_all)

    regions = body.get("regions") if isinstance(body.get("regions"), dict) else {}
    for region_key in ("goo", "tengu", "dm300", "king"):
        raw_val = regions.get(region_key)
        if isinstance(raw_val, dict):
            raw_val = raw_val.get("bonus_items")
        p_reg, e_reg = _validate_catchup_item_list(region_key, raw_val)
        total_parsed += p_reg
        errors.extend(e_reg)

    return {
        "ok": len(errors) == 0,
        "errors": errors,
        "parsed_count": total_parsed,
    }


# --- Streamer Debug (Game WS Proxy) ---

@router.post("/debug/action")
async def debug_action(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    action = str(body.get("action") or "").strip()
    if action not in ALLOWED_DEBUG_ACTIONS:
        return JSONResponse(
            status_code=400,
            content={"ok": False, "error": f"Disallowed debug action: {action!r}"},
        )
    res = await hub.game_ws.send_command(action, {"username": "Streamer"})
    return _debug_response(res)


@router.post("/debug/search")
async def debug_search(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    query = str(body.get("query") or "").strip()
    try:
        limit = max(1, min(100, int(body.get("limit", 12) or 12)))
    except (TypeError, ValueError):
        return JSONResponse(status_code=400, content={"ok": False, "error": "limit must be an integer"})
    res = await hub.game_ws.send_command(
        "streamer_search_items",
        {"username": "Streamer", "query": query, "limit": limit},
    )
    return _debug_response(res)


@router.post("/debug/give-item")
async def debug_give_item(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    item = str(body.get("item") or "").strip()
    if not item:
        return JSONResponse(status_code=400, content={"ok": False, "error": "item is required"})
    try:
        quantity = max(1, min(999, int(body.get("quantity", 1) or 1)))
        level = max(0, min(99, int(body.get("level", 0) or 0)))
    except (TypeError, ValueError):
        return JSONResponse(
            status_code=400, content={"ok": False, "error": "quantity and level must be integers"}
        )
    res = await hub.game_ws.send_command(
        "streamer_give_item",
        {"username": "Streamer", "item": item, "quantity": quantity, "level": level},
    )
    return _debug_response(res)


@router.post("/debug/set-level")
async def debug_set_level(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    try:
        level = int(body.get("level"))
    except (TypeError, ValueError):
        return JSONResponse(status_code=400, content={"ok": False, "error": "level must be an integer"})
    if level < 1 or level > 99:
        return JSONResponse(status_code=400, content={"ok": False, "error": "level must be 1-99"})
    res = await hub.game_ws.send_command(
        "streamer_set_hero_level",
        {"username": "Streamer", "level": level},
    )
    return _debug_response(res)


@router.post("/debug/goto-floor")
async def debug_goto_floor(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    try:
        depth = int(body.get("depth"))
    except (TypeError, ValueError):
        return JSONResponse(status_code=400, content={"ok": False, "error": "depth must be an integer"})
    if depth < 1 or depth > 26:
        return JSONResponse(status_code=400, content={"ok": False, "error": "depth must be 1-26"})
    res = await hub.game_ws.send_command(
        "streamer_goto_floor",
        {"username": "Streamer", "depth": depth},
    )
    return _debug_response(res)


@router.post("/debug/apply-buff")
async def debug_apply_buff(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    hub = _hub(request)
    buff = str(body.get("buff") or "").strip()
    if not buff:
        return JSONResponse(status_code=400, content={"ok": False, "error": "buff is required"})
    raw_dur = body.get("duration")
    try:
        duration = float(raw_dur) if raw_dur is not None and raw_dur != "" else 50.0
    except (TypeError, ValueError):
        return JSONResponse(status_code=400, content={"ok": False, "error": "duration must be a number"})
    if duration <= 0:
        return JSONResponse(status_code=400, content={"ok": False, "error": "duration must be > 0"})
    is_debuff = bool(body.get("is_debuff", False))
    if is_debuff:
        res = await hub.game_ws.send_command(
            "streamer_apply_debuff",
            {"username": "Streamer", "debuff": buff, "duration": duration},
        )
    else:
        res = await hub.game_ws.send_command(
            "streamer_apply_buff",
            {"username": "Streamer", "buff": buff, "duration": duration},
        )
    return _debug_response(res)


# --- Counters & Hero Name ---

@router.get("/counters")
async def get_counters(request: Request) -> dict[str, Any]:
    return await _hub(request).economy.get_counters_payload()


@router.put("/counters")
async def update_counters(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    hub = _hub(request)
    if "total_fard" in body:
        await hub.db.set_counter("total_fard", max(0, int(body["total_fard"])))
    if "nine_challenge_deaths" in body:
        await hub.db.set_counter("nine_challenge_deaths", max(0, int(body["nine_challenge_deaths"])))
    if "streamer_chat_score" in body and isinstance(body["streamer_chat_score"], dict):
        cur = await hub.db.get_counter("streamer_chat_score") or {}
        cur.update(body["streamer_chat_score"])
        await hub.db.set_counter("streamer_chat_score", cur)
    counters = await hub.economy.get_counters_payload()
    await hub.companion_ws.broadcast("counters_update", counters)
    return {"ok": True, "counters": counters}


@router.get("/hero-name")
async def get_hero_name(request: Request) -> dict[str, Any]:
    return await _hub(request).hero_name.get_full_state()


@router.put("/hero-name/blocklist")
async def set_hero_blocklist(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    words = body.get("blocklist") or []
    updated = await _hub(request).hero_name.set_blocklist(list(words))
    return {"ok": True, "blocklist": updated}


@router.post("/hero-name/poll/start")
async def start_hero_poll(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    payload = body or {}
    count = int(payload.get("count", 4) or 4)
    duration_sec = int(payload.get("duration_sec", 60) or 60)
    title = str(payload.get("title") or "Name the hero")
    raw_platforms = payload.get("platforms")
    platforms = list(raw_platforms) if isinstance(raw_platforms, list) else None
    cp_per_vote = int(payload.get("channel_points_per_vote", 0) or 0)
    force = bool(payload.get("force", False))
    ok, data = await _hub(request).hero_name.start_poll(
        count,
        duration_sec=duration_sec,
        title=title,
        platforms=platforms,
        trigger="admin",
        channel_points_per_vote=cp_per_vote,
        force=force,
    )
    return JSONResponse(status_code=200 if ok else 400, content={"ok": ok, "data": data})


@router.post("/hero-name/poll/finalize")
async def finalize_hero_poll(request: Request) -> JSONResponse:
    ok, data = await _hub(request).hero_name.finalize_poll(end_native=True, reason="admin")
    return JSONResponse(status_code=200 if ok else 400, content={"ok": ok, "data": data})


@router.post("/hero-name/apply")
async def apply_hero_name(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    payload = body or {}
    raw_name = payload.get("name")
    name = str(raw_name) if raw_name is not None else None
    ok, data = await _hub(request).hero_name.apply_hero_name_to_game(name)
    if ok:
        return JSONResponse(status_code=200, content={"ok": True, "data": data})
    err = str(data.get("error") or (data.get("result") or {}).get("error") or "Failed to apply hero name")
    low = err.lower()
    status = 503 if ("not connected" in low or "unavailable" in low or "timed out" in low) else 400
    return JSONResponse(status_code=status, content={"ok": False, "error": err, "data": data})


# --- Custom Cross-Platform Polls (Twitch + YouTube) ---

@router.get("/polls")
async def get_custom_poll_state(request: Request) -> dict[str, Any]:
    return await _hub(request).polls.get_state()


@router.post("/polls/start")
async def start_custom_poll(
    request: Request, body: dict[str, Any] = Body(...)
) -> JSONResponse:
    title = str(body.get("title") or "")
    raw_options = body.get("options")
    options = [str(o) for o in raw_options] if isinstance(raw_options, list) else []
    duration_sec = int(body.get("duration_sec", 60) or 60)
    raw_platforms = body.get("platforms")
    platforms = list(raw_platforms) if isinstance(raw_platforms, list) else None
    cp_per_vote = int(body.get("channel_points_per_vote", 0) or 0)
    announce_winner = bool(body.get("announce_winner", True))
    force = bool(body.get("force", False))
    ok, data = await _hub(request).polls.start_poll(
        title=title,
        options=options,
        duration_sec=duration_sec,
        platforms=platforms,
        channel_points_per_vote=cp_per_vote,
        announce_winner=announce_winner,
        trigger="admin",
        force=force,
    )
    if ok:
        return JSONResponse(status_code=200, content={"ok": True, "data": data})
    return JSONResponse(
        status_code=400,
        content={"ok": False, "error": str(data.get("error") or "Failed to start poll"), "data": data},
    )


@router.post("/polls/end")
async def end_custom_poll(
    request: Request, body: Optional[dict[str, Any]] = Body(default=None)
) -> JSONResponse:
    payload = body or {}
    announce_override = payload.get("announce_winner") if "announce_winner" in payload else None
    ok, data = await _hub(request).polls.finalize_poll(
        end_native=True,
        reason="admin",
        announce_override=bool(announce_override) if announce_override is not None else None,
    )
    if ok:
        return JSONResponse(status_code=200, content={"ok": True, "data": data})
    return JSONResponse(
        status_code=400,
        content={"ok": False, "error": str(data.get("error") or "Failed to end poll"), "data": data},
    )


# --- Companion Settings & Profiles ---

@router.get("/companion/settings")
async def get_companion_settings(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    state = await hub.settings_store.get_state()
    state["profile_records"] = await hub.settings_store.list_profiles()
    return state


@router.put("/companion/settings")
async def update_companion_settings(request: Request, body: dict[str, Any] = Body(...)) -> dict[str, Any]:
    hub = _hub(request)
    settings = body.get("settings") if isinstance(body.get("settings"), dict) else body
    sync = await hub.settings_store.update_settings(
        settings=settings,
        profile_name=body.get("profile_name"),
        merge=bool(body.get("merge", True)),
        source="admin_ui",
    )
    return {"ok": True, "sync": sync}


@router.post("/companion/profiles")
async def create_companion_profile(request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    name = str(body.get("profile_name") or "").strip()
    if not name:
        return JSONResponse(status_code=400, content={"ok": False, "error": "profile_name required"})
    sync = await _hub(request).settings_store.save_profile(
        name,
        body.get("settings"),
        activate=bool(body.get("activate", True)),
        source="admin_ui",
    )
    return JSONResponse(status_code=200, content={"ok": True, "sync": sync})


@router.post("/companion/profiles/{name}/select")
async def select_companion_profile(name: str, request: Request) -> JSONResponse:
    sync = await _hub(request).settings_store.select_profile(name, source="admin_ui")
    if sync is None:
        return JSONResponse(status_code=404, content={"ok": False, "error": f"Profile '{name}' not found"})
    return JSONResponse(status_code=200, content={"ok": True, "sync": sync})


@router.delete("/companion/profiles/{name}")
async def delete_companion_profile(name: str, request: Request) -> JSONResponse:
    ok, sync = await _hub(request).settings_store.delete_profile(name, source="admin_ui")
    if not ok:
        return JSONResponse(status_code=400, content={"ok": False, "error": f"Cannot delete profile '{name}'"})
    return JSONResponse(status_code=200, content={"ok": True, "sync": sync})


# --- OBS UI Rules ---

@router.get("/obs/rules")
async def get_obs_rules(request: Request) -> dict[str, Any]:
    hub = _hub(request)
    return {
        "inv_layout": await hub.db.get_obs_rule("inv_layout", DEFAULT_OBS_INV_LAYOUT),
        "ui_actions": await hub.db.get_obs_rule("ui_actions", DEFAULT_OBS_UI_ACTIONS),
    }


@router.put("/obs/rules/{rule_key}")
async def update_obs_rule(rule_key: str, request: Request, body: dict[str, Any] = Body(...)) -> JSONResponse:
    if rule_key not in ("inv_layout", "ui_actions"):
        return JSONResponse(status_code=400, content={"ok": False, "error": "rule_key must be inv_layout or ui_actions"})
    saved = await _hub(request).db.set_obs_rule(rule_key, body)
    return JSONResponse(status_code=200, content={"ok": True, "rule_key": rule_key, "config": saved})


# --- Audit Log & Live Inspector ---

@router.get("/audit")
async def get_audit_log(
    request: Request,
    limit: int = Query(default=100, ge=1, le=500),
    category: str = Query(default=""),
) -> dict[str, Any]:
    rows = await _hub(request).db.list_audit(limit=limit, category=category)
    return {"events": rows}


@router.get("/inspector/recent")
async def get_inspector_recent(
    request: Request, limit: int = Query(default=100, ge=1, le=300)
) -> dict[str, Any]:
    return {"events": _hub(request).get_recent_inspector_events(limit=limit)}
