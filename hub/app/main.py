"""FastAPI entrypoint for SPD Stream Ecosystem 2.0 Stream Hub."""
from __future__ import annotations

import logging
import time
from contextlib import asynccontextmanager
from typing import Any, Optional

from fastapi import FastAPI, WebSocket, WebSocketDisconnect
from fastapi.responses import FileResponse, RedirectResponse
from fastapi.staticfiles import StaticFiles

from hub.app.config import WEB_ROOT, HubSettings, load_settings
from hub.app.logging_setup import configure_hub_logging
from hub.app.routes.admin import router as admin_router
from hub.app.routes.chat_overlay import router as chat_overlay_router
from hub.app.routes.playalong import router as playalong_router
from hub.app.routes.simulator import router as simulator_router
from hub.app.routes.streamdeck import router as streamdeck_router
from hub.app.runtime import HubRuntime

logger = logging.getLogger("hub.main")


def create_app(settings: Optional[HubSettings] = None) -> FastAPI:
    """Create a configured FastAPI Stream Hub application instance."""
    configure_hub_logging()
    resolved_settings = settings or load_settings()
    runtime = HubRuntime(resolved_settings)

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        app.state.hub = runtime
        logger.info(
            "Starting Stream Hub on %s:%s (db=%s)",
            resolved_settings.host,
            resolved_settings.port,
            resolved_settings.db_path,
        )
        await runtime.start()
        try:
            yield
        finally:
            logger.info("Stopping Stream Hub")
            await runtime.stop()

    app = FastAPI(
        title="SPD Stream Hub 2.0",
        version="2.0.0",
        lifespan=lifespan,
    )
    app.state.hub = runtime

    # REST routers
    app.include_router(admin_router)
    app.include_router(chat_overlay_router)
    app.include_router(playalong_router)
    app.include_router(streamdeck_router)
    app.include_router(simulator_router)

    @app.get("/health")
    async def health() -> dict[str, Any]:
        return {
            "ok": True,
            "version": "2.0.0",
            "ts": int(time.time()),
            "connections": runtime.get_connections_payload(),
            "companion_clients": runtime.companion_ws.client_count,
        }

    # --- WebSocket endpoints ---

    @app.websocket("/ws/companion")
    async def ws_companion(ws: WebSocket) -> None:
        await runtime.companion_ws.connect(ws)
        try:
            while True:
                frame = await ws.receive_json()
                await runtime.companion_ws.handle_inbound(frame, ws=ws)
        except (WebSocketDisconnect, RuntimeError):
            pass
        except Exception as exc:
            logger.warning("Unexpected error in /ws/companion handler: %s", exc)
        finally:
            await runtime.companion_ws.disconnect(ws)

    @app.websocket("/ws/streamerbot")
    async def ws_streamerbot(ws: WebSocket) -> None:
        await runtime.streamerbot_ws.connect(ws)
        try:
            while True:
                frame = await ws.receive_json()
                await runtime.streamerbot_ws.handle_inbound(frame, ws=ws)
        except (WebSocketDisconnect, RuntimeError):
            pass
        except Exception as exc:
            logger.warning("Unexpected error in /ws/streamerbot handler: %s", exc)
        finally:
            await runtime.streamerbot_ws.disconnect(ws)

    @app.websocket("/ws/inspector")
    async def ws_inspector(ws: WebSocket) -> None:
        await runtime.connect_inspector(ws)
        try:
            while True:
                await ws.receive_text()
        except (WebSocketDisconnect, RuntimeError):
            pass
        except Exception as exc:
            logger.warning("Unexpected error in /ws/inspector handler: %s", exc)
        finally:
            runtime.disconnect_inspector(ws)

    @app.websocket("/ws/chat")
    async def ws_chat(ws: WebSocket) -> None:
        await runtime.chat_overlay.connect(ws)
        try:
            while True:
                await ws.receive_text()
        except (WebSocketDisconnect, RuntimeError):
            pass
        except Exception as exc:
            logger.warning("Unexpected error in /ws/chat handler: %s", exc)
        finally:
            runtime.chat_overlay.disconnect(ws)

    # --- Admin Web UI (/points-config) ---

    @app.get("/")
    async def root_redirect() -> RedirectResponse:
        return RedirectResponse(url="/points-config")

    @app.get("/points-config")
    async def points_config_page() -> FileResponse:
        return FileResponse(str(WEB_ROOT / "index.html"))

    if WEB_ROOT.is_dir():
        app.mount("/static", StaticFiles(directory=str(WEB_ROOT)), name="web_static")

    return app


app = create_app()
