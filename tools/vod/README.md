# Post-Stream VOD Pipeline (`tools/vod/`)

Automated post-stream processing for **Shattered Pixel Dungeon** recordings: extracts isolated microphone audio (Track 2), transcribes speech with Faster-Whisper + SPD lexicon cleanup, merges gameplay telemetry into `session_story.json`, optionally generates a Gemini Edit Decision List (`cuts.json`), exports a DaVinci Resolve FCP7 XML timeline (`timeline_resolve.xml`), writes timeline-aligned `.srt` captions, and prepares subtitle sidecars for vertical Backtrack Shorts.

All scripts work identically whether invoked from the repository root (`python tools/vod/<script>.py`) or from inside `tools/vod/` (`python <script>.py`).

---

## 1. Setup

### Prerequisites
- **Python 3.10+**
- **`ffmpeg` and `ffprobe`** installed and available on `PATH`
- **DaVinci Resolve** (imports generated FCP7 `.xml` timelines and `.srt` subtitle tracks)

### Python Environment
You can install into a dedicated venv or your Stream Hub venv:

```powershell
python -m venv tools\vod\.venv
tools\vod\.venv\Scripts\python.exe -m pip install -r tools\vod\requirements.txt
```

#### Optional: NVIDIA CUDA (GPU Whisper Acceleration)
`whisper_cuda.py` auto-discovers CUDA 12 `cublas64_12.dll` / `cudnn64_9.dll` from installed `nvidia-cublas-cu12` and `nvidia-cudnn-cu12` Python packages (or system CUDA on `PATH`). If CUDA DLLs are missing, transcription automatically falls back to CPU (`int8`).

```powershell
tools\vod\.venv\Scripts\python.exe -m pip install nvidia-cublas-cu12 nvidia-cudnn-cu12
```

### Gemini API Key & Environment Overrides
`generate_cuts_gemini.py` loads `GEMINI_API_KEY` (or `GOOGLE_API_KEY`) in this order:
1. Process environment (`GEMINI_API_KEY` or `GOOGLE_API_KEY`)
2. Gitignored `runtime/data/secrets.env` (override location with `HUB_DATA_DIR` or `SPD_SECRETS_ENV`)
3. Windows `HKCU\Environment` user registry variables (Windows only)

Example `runtime/data/secrets.env` entry:
```env
GEMINI_API_KEY=your-gemini-api-key-here
```

If no Gemini key is configured (or the API call fails), `process_stream.py` fails soft to speech-snapped telemetry heuristics (`generate_resolve_xml.py`).

#### Optional Path Environment Variables
| Variable | Default | Purpose |
|---|---|---|
| `SPD_VIDEOS_DIR` | `~/Videos` | Root directory containing OBS `.mp4` recordings and `Backtrack*.mp4` clips |
| `SPD_SESSIONS_DIR` | `<SPD_VIDEOS_DIR>/Stream_Sessions` | Organized per-stream session folders |
| `SPD_TELEMETRY_DIR` | `runtime/data/telemetry_logs` | Directory containing `telemetry_*.jsonl` logs |
| `HUB_DATA_DIR` | `runtime/data` | Stream Hub runtime data directory (`config.json`, `secrets.env`) |
| `SPD_SECRETS_ENV` | `<HUB_DATA_DIR>/secrets.env` | Explicit path to `secrets.env` |

---

## 2. Script Reference

### `check_stream_pipeline.py` — Preflight Check
Verifies `ffmpeg`/`ffprobe`, writable `Videos` and `telemetry_logs` folders, Stream Hub (`127.0.0.1:5000`), OBS WebSocket (`obs_ws_url` from `runtime/data/config.json`, fallback ports `4455`/`4456`), Game WebSocket (`127.0.0.1:5001`), Gemini API key, and CUDA DLLs.

```powershell
python tools/vod/check_stream_pipeline.py
```

### `process_stream.py` — End-to-End Post-Stream Pipeline
Packages the latest (or specified) recording into `<SPD_SESSIONS_DIR>/<session>/`:
1. Extracts Track 2 (isolated mic; falls back to Track 1) and runs Faster-Whisper + `game_vocabulary.txt` cleanup.
2. Parses matching telemetry `.jsonl` (applying `session_sync` clock skew) and collects matching `Backtrack*.mp4` clips into `shorts/`.
3. Writes `session_story.json`.
4. Requests `cuts.json` from Gemini (fail-soft to heuristics).
5. Generates `timeline_resolve.xml` with speech-snapped cuts and color-coded markers.
6. Writes `captions_full.srt` (master VOD clock) and `captions.srt` (edited timeline clock).
7. Writes `.srt` subtitle sidecars for every clip in `shorts/`.

```powershell
# Auto-resolve newest recording from telemetry / ~/Videos
python tools/vod/process_stream.py

# Target a specific video, telemetry log, or existing session folder
python tools/vod/process_stream.py path/to/recording.mp4
python tools/vod/process_stream.py path/to/Stream_Sessions/My_Session --telemetry-dir path/to/telemetry_logs
```

### `generate_cuts_gemini.py` — Standalone Gemini EDL
Generates `cuts.json` from an existing `session_story.json` using `editor_agent_prompt.md` (plus optional per-session `edit_notes.md`).

```powershell
python tools/vod/generate_cuts_gemini.py path/to/session_folder
```

### `generate_resolve_xml.py` — Standalone DaVinci Resolve XML
Builds `timeline_resolve.xml` from `session_story.json` (and `cuts.json` if present, otherwise telemetry heuristics) with speech-snapped clip boundaries and 4 audio tracks (`A1` Master, `A2` Mic, `A3` Alerts, `A4` Game).

```powershell
python tools/vod/generate_resolve_xml.py path/to/session_folder [optional_cuts.json]
```

### `sync_resolve_export.py` — Round-Trip Resolve Sync
After manually trimming/reordering clips in DaVinci Resolve, export **File → Export → Timeline... (FCP 7 XML)** (default `mycut.xml` in the session folder) and run:

```powershell
python tools/vod/sync_resolve_export.py path/to/session_folder [edited.xml]
```

Writes updated `captions.srt`, `cuts_edited.json`, and `<stem>_marked.xml` with remapped timeline markers.

### `polish_shorts.py` — Vertical Shorts Subtitles
Generates bite-sized `.srt` sidecars for vertical `Backtrack*.mp4` clips (no burn-in by default; pass `--burn` for `.ass` + NVENC/libx264 burn-in).

```powershell
python tools/vod/polish_shorts.py path/to/session_or_clip.mp4
python tools/vod/polish_shorts.py path/to/clip.mp4 --burn
```

### `generate_multi_run_compile.py` — Multi-Session Compile
Combines multiple `session_folder`s into a single multi-master `cuts.json` and `timeline_resolve.xml` using a custom brief (`--prompt`).

```powershell
python tools/vod/generate_multi_run_compile.py `
  --out ~/Videos/Stream_Sessions/Multi_Run_Compile `
  --prompt path/to/brief.md `
  --sessions ~/Videos/Stream_Sessions/Session_1 ~/Videos/Stream_Sessions/Session_2
```

### `test_transcribe.py` — Mic Transcription Sanity Check
Extracts Track 2 from the latest (or specified) `.mp4` and prints a combined speech + telemetry timeline to stdout.

```powershell
python tools/vod/test_transcribe.py [optional_video.mp4]
```

---

## 3. DaVinci Resolve Import Workflow

1. Run `python tools/vod/process_stream.py`.
2. In DaVinci Resolve: **File → Import → Timeline...** (`Ctrl+Shift+I`) and select `<session>/timeline_resolve.xml`.
3. Import `<session>/captions.srt` onto the Subtitle track (matches the edited cut timeline, whereas `captions_full.srt` matches the unedited master VOD).
4. *(Optional)* If you edit the cut further in Resolve, export FCP7 XML as `<session>/mycut.xml`, run `sync_resolve_export.py <session>`, re-import `mycut_marked.xml`, and replace the Subtitle track with the regenerated `captions.srt`.

---

## 4. Tests

Lightweight unit and syntax tests run without a GPU, `faster-whisper`, `ffmpeg`, or a live Gemini API key:

```powershell
hub\.venv\Scripts\python.exe -m pytest tools/vod/test_vod_pipeline.py -v
```
