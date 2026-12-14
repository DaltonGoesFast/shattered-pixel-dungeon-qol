"""Shared pytest fixtures for Stream Hub 2.0 tests."""
from __future__ import annotations

from pathlib import Path

import pytest
import pytest_asyncio
from fastapi.testclient import TestClient

from hub.app.config import HubSettings, load_settings
from hub.app.main import create_app
from hub.app.runtime import HubRuntime


@pytest.fixture()
def hub_settings(tmp_path: Path) -> HubSettings:
    data_dir = tmp_path / "data"
    return load_settings(data_dir=data_dir, enable_outbound_bridges=False)


@pytest_asyncio.fixture()
async def hub_runtime(hub_settings: HubSettings):
    rt = HubRuntime(hub_settings)
    await rt.start()
    try:
        yield rt
    finally:
        await rt.stop()


@pytest.fixture()
def client(hub_settings: HubSettings):
    app = create_app(hub_settings)
    with TestClient(app) as tc:
        yield tc
