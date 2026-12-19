---
name: spd-vod
description: >-
  Use this skill when working on the post-stream VOD pipeline (tools/vod/),
  Faster-Whisper / CUDA transcription, SPD game_vocabulary cleanup, Gemini EDL
  generation (cuts.json), DaVinci Resolve XML export/sync (timeline_resolve.xml),
  SRT captions, Backtrack Shorts (polish_shorts.py), or test_vod_pipeline.py.
---

# Post-Stream VOD Pipeline (`tools/vod/`)

Automated post-stream editing pipeline for Shattered Pixel Dungeon recordings: extracts isolated mic audio (Track 2), transcribes via Faster-Whisper + SPD vocabulary cleanup, merges `telemetry_*.jsonl` into `session_story.json`, optionally generates Gemini EDLs (`cuts.json`), builds DaVinci Resolve FCP7 XML (`timeline_resolve.xml`) + `.srt` captions, and polishes vertical Backtrack Shorts. See [tools/vod/README.md](../../tools/vod/README.md).

## Scope & Entry-Point File Map

- **Orchestration & Preflight (`tools/vod/`):**
  - `process_stream.py` — End-to-end single-stream pipeline (`<SPD_SESSIONS_DIR>/<session>/`).
  - `check_stream_pipeline.py` — Preflight check (`ffmpeg`/`ffprobe`, writable dirs, Hub `:5000`, OBS WS, Game WS `:5001`, Gemini key, CUDA DLLs).
  - `generate_multi_run_compile.py` — Combines multiple session folders into one multi-master `cuts.json` + `timeline_resolve.xml` via `--prompt`.
- **Transcription & Vocabulary (`tools/vod/`):**
  - `whisper_cuda.py` — Faster-Whisper wrapper with CUDA 12 auto-discovery and CPU `int8` fallback.
  - `game_vocab_utils.py` & `game_vocabulary.txt` — SPD lexicon prompt/post-cleanup for Whisper.
- **EDL & DaVinci Resolve (`tools/vod/`):**
  - `generate_cuts_gemini.py` & `editor_agent_prompt.md` — Gemini EDL (`cuts.json`) generator.
  - `generate_resolve_xml.py` — Builds `timeline_resolve.xml` (4 audio tracks: A1 Master, A2 Mic, A3 Alerts, A4 Game) + `captions.srt` / `captions_full.srt`.
  - `sync_resolve_export.py` — Round-trip sync after manual trims in DaVinci Resolve (reads exported FCP7 XML, remaps `captions.srt`, `cuts_edited.json`, and markers).
- **Shorts (`tools/vod/`):**
  - `polish_shorts.py` — Generates bite-sized `.srt` sidecars for vertical `Backtrack*.mp4` clips (`--burn` for `.ass` + NVENC/libx264 burn-in).
- **Tests (`tools/vod/`):** `test_vod_pipeline.py`, `test_transcribe.py`.

## Pipeline Data Flow

1. OBS `.mp4` (Track 2 isolated mic; fallback Track 1) + `telemetry_*.jsonl` (clock-skew synced via `session_sync`) + `Backtrack*.mp4` → `session_story.json`.
2. `session_story.json` + `editor_agent_prompt.md` → `cuts.json` (Gemini API, or speech-snapped telemetry heuristics on fail-soft).
3. `session_story.json` + `cuts.json` → `timeline_resolve.xml` + `captions_full.srt` + `captions.srt` + `shorts/*.srt`.

## Subsystem Invariants & Footguns

- **Dual-CWD compatibility:** All scripts must run cleanly from both repo root (`python tools/vod/<script>.py`) and inside `tools/vod/` (`python <script>.py`).
- **No hardcoded user paths:** Never hardcode machine-specific home paths. Respect `SPD_VIDEOS_DIR` (default `~/Videos`), `SPD_SESSIONS_DIR`, `SPD_TELEMETRY_DIR` (default `runtime/data/telemetry_logs`), `HUB_DATA_DIR` (default `runtime/data`), and `SPD_SECRETS_ENV`.
- **Gemini API key lookup & fail-soft:** `generate_cuts_gemini.py` checks env (`GEMINI_API_KEY` / `GOOGLE_API_KEY`) → `runtime/data/secrets.env` → Windows `HKCU\Environment` registry. If missing or an API call fails, `process_stream.py` must fail soft to heuristic cuts in `generate_resolve_xml.py`.
- **CUDA fail-soft:** `whisper_cuda.py` auto-discovers `cublas64_12.dll` / `cudnn64_9.dll` and falls back to CPU `int8` if unavailable.
- **No secrets in Git:** Never commit `GEMINI_API_KEY` or personal session recordings.

## Verify & Restart

- **Run VOD pipeline tests:**
  ```powershell
  hub\.venv\Scripts\python.exe -m pytest tools\vod\test_vod_pipeline.py
  ```
  *(Or use `tools\vod\.venv\Scripts\python.exe` if a dedicated VOD venv is installed.)*
- **Run live environment preflight:**
  ```powershell
  hub\.venv\Scripts\python.exe tools\vod\check_stream_pipeline.py
  ```
- **What to restart:** No long-running daemon — CLI scripts run on demand; re-import generated `.xml`/`.srt` into **DaVinci Resolve** if already open.
