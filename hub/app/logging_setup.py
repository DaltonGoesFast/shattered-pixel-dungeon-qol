"""Logging configuration for Stream Hub (`hub.*`)."""
from __future__ import annotations

import logging
import os
import sys

_HANDLER_TAG = "_spd_hub_handler"


class _DynamicStderrHandler(logging.StreamHandler):
    """StreamHandler that always writes to the current `sys.stderr` (pytest capsys-safe)."""

    def __init__(self) -> None:
        super().__init__(sys.stderr)

    @property
    def stream(self):  # type: ignore[override]
        return sys.stderr

    @stream.setter
    def stream(self, _value) -> None:
        pass


def _resolve_log_level() -> int:
    raw = os.environ.get("SPD_HUB_LOG_LEVEL", "INFO").strip().upper()
    level = getattr(logging, raw, None)
    return level if isinstance(level, int) else logging.INFO


def configure_hub_logging() -> logging.Logger:
    """Configure the `hub` logger hierarchy idempotently and return it."""
    logger = logging.getLogger("hub")
    level = _resolve_log_level()
    logger.setLevel(level)
    logger.propagate = False

    watchdog = os.environ.get("SPD_HUB_WATCHDOG", "").strip() == "1"
    if watchdog:
        fmt = "%(levelname)-7s [%(name)s] %(message)s"
        formatter = logging.Formatter(fmt)
    else:
        fmt = "%(asctime)s %(levelname)-7s [%(name)s] %(message)s"
        formatter = logging.Formatter(fmt, datefmt="%Y-%m-%d %H:%M:%S")

    handler: logging.StreamHandler | None = None
    for existing in logger.handlers:
        if getattr(existing, _HANDLER_TAG, False):
            handler = existing  # type: ignore[assignment]
            break

    if handler is None:
        handler = _DynamicStderrHandler()
        setattr(handler, _HANDLER_TAG, True)
        logger.addHandler(handler)

    handler.setLevel(level)
    handler.setFormatter(formatter)
    return logger
