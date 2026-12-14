"""
check_stream_pipeline.py - Preflight checks before a stream.

PASS/FAIL/WARN for Stream Hub, OBS WS, game WS, Gemini key, CUDA, ffmpeg, Videos & telemetry dirs.
Hard failures (missing ffmpeg / Videos / telemetry dir) exit non-zero. Soft warnings do not.
"""

from __future__ import annotations

import os
import sys
import json
import shutil
import socket
from urllib.parse import urlparse

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.normpath(os.path.join(SCRIPT_DIR, "..", ".."))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

RUNTIME_DATA_DIR = os.path.abspath(
    os.path.expanduser(os.environ.get("HUB_DATA_DIR") or os.path.join(REPO_ROOT, "runtime", "data"))
)
CONFIG_PATH = os.path.join(RUNTIME_DATA_DIR, "config.json")
TELEMETRY_DIR = os.path.abspath(
    os.path.expanduser(os.environ.get("SPD_TELEMETRY_DIR") or os.path.join(RUNTIME_DATA_DIR, "telemetry_logs"))
)
VIDEOS_DIR = os.path.abspath(os.path.expanduser(os.environ.get("SPD_VIDEOS_DIR") or "~/Videos"))
DEFAULT_OBS_PORTS = [4455, 4456]
DEFAULT_HUB_HOST, DEFAULT_HUB_PORT = "127.0.0.1", 5000
DEFAULT_GAME_HOST, DEFAULT_GAME_PORT = "127.0.0.1", 5001

hard_fail = 0
warns = 0


def ok(msg):
    print(f"  PASS  {msg}")


def warn(msg):
    global warns
    warns += 1
    print(f"  WARN  {msg}")


def fail(msg, hard=True):
    global hard_fail
    if hard:
        hard_fail += 1
        print(f"  FAIL  {msg}")
    else:
        warn(msg)


def tcp_open(host, port, timeout=1.5) -> bool:
    try:
        with socket.create_connection((host, port), timeout=timeout):
            return True
    except Exception:
        return False


def _load_hub_config(config_path: str | None = None) -> dict:
    cfg_path = config_path or CONFIG_PATH
    if not os.path.exists(cfg_path):
        return {}
    try:
        with open(cfg_path, encoding="utf-8") as f:
            data = json.load(f)
        return data if isinstance(data, dict) else {}
    except Exception:
        return {}


def _parse_ws_host_port(url: str, default_host: str, default_port: int) -> tuple[str, int]:
    if not url:
        return default_host, default_port
    try:
        parsed = urlparse(url)
        host = parsed.hostname or default_host
        port = parsed.port or default_port
        return host, int(port)
    except Exception:
        return default_host, default_port


def obs_ports_to_check(config_path: str | None = None) -> list[int]:
    ports = list(DEFAULT_OBS_PORTS)
    data = _load_hub_config(config_path)
    url = str(data.get("obs_ws_url") or "").strip()
    if url:
        _, port = _parse_ws_host_port(url, "127.0.0.1", DEFAULT_OBS_PORTS[0])
        if port not in ports:
            ports.insert(0, port)
        elif ports[0] != port:
            ports.remove(port)
            ports.insert(0, port)
    return ports


def check_gemini_key():
    try:
        from generate_cuts_gemini import load_api_key
        key = load_api_key()
    except Exception:
        key = os.environ.get("GEMINI_API_KEY") or os.environ.get("GOOGLE_API_KEY") or ""
    if key.strip():
        ok(f"GEMINI_API_KEY present ({len(key.strip())} chars)")
        return
    warn("GEMINI_API_KEY / GOOGLE_API_KEY missing (env or runtime/data/secrets.env) — process_stream will fail-soft to heuristic cuts")


def main():
    print("=" * 65)
    print("   STREAM PIPELINE PREFLIGHT")
    print("=" * 65)

    cfg = _load_hub_config()
    hub_host = str(cfg.get("host") or DEFAULT_HUB_HOST)
    hub_port = int(cfg.get("port") or DEFAULT_HUB_PORT)
    obs_host, _ = _parse_ws_host_port(str(cfg.get("obs_ws_url") or ""), "127.0.0.1", DEFAULT_OBS_PORTS[0])
    game_host, game_port = _parse_ws_host_port(
        str(cfg.get("game_ws_url") or ""), DEFAULT_GAME_HOST, DEFAULT_GAME_PORT
    )

    # ffmpeg / ffprobe
    ffmpeg = shutil.which("ffmpeg")
    ffprobe = shutil.which("ffprobe")
    if ffmpeg:
        ok(f"ffmpeg on PATH ({ffmpeg})")
    else:
        fail("ffmpeg not found on PATH")
    if ffprobe:
        ok(f"ffprobe on PATH ({ffprobe})")
    else:
        fail("ffprobe not found on PATH")

    # Videos dir
    if os.path.isdir(VIDEOS_DIR):
        test_path = os.path.join(VIDEOS_DIR, ".pipeline_write_test")
        try:
            with open(test_path, "w", encoding="utf-8") as f:
                f.write("ok")
            os.remove(test_path)
            ok(f"Videos dir writable ({VIDEOS_DIR})")
        except Exception as e:
            fail(f"Videos dir not writable: {e}")
    else:
        fail(f"Videos dir missing: {VIDEOS_DIR}")

    # Telemetry dir
    try:
        os.makedirs(TELEMETRY_DIR, exist_ok=True)
        test_path = os.path.join(TELEMETRY_DIR, ".pipeline_write_test")
        with open(test_path, "w", encoding="utf-8") as f:
            f.write("ok")
        os.remove(test_path)
        ok(f"telemetry_logs writable ({TELEMETRY_DIR})")
    except Exception as e:
        fail(f"telemetry_logs not writable: {e}")

    # Stream Hub
    if tcp_open(hub_host, hub_port):
        ok(f"Stream Hub reachable on {hub_host}:{hub_port}")
    else:
        warn(f"Stream Hub not up on {hub_host}:{hub_port} — start with scripts/launch-stream.ps1 before streaming")

    # OBS WebSocket
    obs_ok = False
    obs_ports = obs_ports_to_check()
    for port in obs_ports:
        if tcp_open(obs_host, port):
            ok(f"OBS WebSocket reachable on {obs_host}:{port}")
            obs_ok = True
            break
    if not obs_ok:
        warn(f"OBS WebSocket not reachable on {obs_host}:{obs_ports} — start OBS + enable WebSocket before recording")

    # Game WebSocket
    if tcp_open(game_host, game_port):
        ok(f"Game WebSocket reachable on {game_host}:{game_port}")
    else:
        warn(f"Game WebSocket not up on {game_host}:{game_port} — start the jar when streaming (OK if pre-launch)")

    # Gemini
    check_gemini_key()

    # CUDA
    try:
        from whisper_cuda import setup_cuda_dlls, cuda_runtime_available
        setup_cuda_dlls()
        if cuda_runtime_available():
            ok("NVIDIA CUDA Whisper runtime DLLs discoverable")
        else:
            warn("CUDA runtime DLLs not found — Whisper may fall back to CPU")
    except Exception as e:
        warn(f"CUDA check error: {e}")

    print("=" * 65)
    if hard_fail:
        print(f"   RESULT: {hard_fail} hard failure(s), {warns} warning(s)")
        print("=" * 65)
        sys.exit(1)
    print(f"   RESULT: ready ({warns} warning(s))")
    print("=" * 65)
    sys.exit(0)


if __name__ == "__main__":
    main()
