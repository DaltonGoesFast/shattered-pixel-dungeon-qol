"""Lightweight unit and syntax tests for tools/vod/ (no GPU, Whisper, ffmpeg, or Gemini key required)."""
from __future__ import annotations

import importlib
import json
import os
import py_compile
import re
import subprocess
import sys
from pathlib import Path
from xml.etree import ElementTree as ET

import pytest

VOD_DIR = Path(__file__).resolve().parent
REPO_ROOT = VOD_DIR.parent.parent

if str(VOD_DIR) not in sys.path:
    sys.path.insert(0, str(VOD_DIR))

ALL_VOD_MODULES = [
    "check_stream_pipeline",
    "game_vocab_utils",
    "generate_cuts_gemini",
    "generate_multi_run_compile",
    "generate_resolve_xml",
    "polish_shorts",
    "process_stream",
    "sync_resolve_export",
    "test_transcribe",
    "whisper_cuda",
]


# ---------------------------------------------------------------------------
# 1. Syntax, imports, static hygiene, and dual-CWD invocation
# ---------------------------------------------------------------------------

@pytest.mark.parametrize("mod_name", ALL_VOD_MODULES)
def test_module_compiles_and_imports_without_gpu(mod_name: str) -> None:
    src = VOD_DIR / f"{mod_name}.py"
    assert src.is_file(), f"Missing module {src}"
    py_compile.compile(str(src), doraise=True)
    mod = importlib.import_module(mod_name)
    assert mod is not None


def test_no_hardcoded_user_paths_or_legacy_v1_refs() -> None:
    forbidden_patterns = [
        re.compile(r"[A-Za-z]:[/\\]Users[/\\]", re.IGNORECASE),
        re.compile(r"Lastest UI", re.IGNORECASE),
        re.compile(r"secrets\.local\.json", re.IGNORECASE),
        re.compile(r"\bpython\s+scripts[/\\]", re.IGNORECASE),
    ]
    checked = list(VOD_DIR.glob("*.py")) + list(VOD_DIR.glob("*.md"))
    for path in checked:
        if path.name == "test_vod_pipeline.py":
            continue
        text = path.read_text(encoding="utf-8")
        for pat in forbidden_patterns:
            m = pat.search(text)
            assert m is None, f"Forbidden legacy/hardcoded pattern {pat.pattern!r} in {path.name}: {m.group(0)!r}"


@pytest.mark.parametrize("cwd", [REPO_ROOT, VOD_DIR])
@pytest.mark.parametrize(
    "script_rel,args,expected_rc",
    [
        ("process_stream.py", ["--help"], 0),
        ("polish_shorts.py", ["--help"], 0),
        ("generate_multi_run_compile.py", ["--help"], 0),
        ("test_transcribe.py", ["--help"], 0),
        ("generate_cuts_gemini.py", [], 2),
        ("sync_resolve_export.py", [], 2),
    ],
)
def test_scripts_runnable_from_repo_root_and_vod_dir(
    cwd: Path, script_rel: str, args: list[str], expected_rc: int
) -> None:
    script_path = VOD_DIR / script_rel
    res = subprocess.run(
        [sys.executable, str(script_path), *args],
        cwd=str(cwd),
        capture_output=True,
        text=True,
        timeout=15,
    )
    assert res.returncode == expected_rc, f"{script_rel} in {cwd}: rc={res.returncode}, stderr={res.stderr}"


# ---------------------------------------------------------------------------
# 2. Secrets & env loading (generate_cuts_gemini.py)
# ---------------------------------------------------------------------------

def test_parse_env_file_and_load_api_key_priority(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    import generate_cuts_gemini as gcg

    secrets_file = tmp_path / "secrets.env"
    secrets_file.write_text(
        "# comment\n"
        "\n"
        "export GEMINI_API_KEY=\"from-secrets-env\"\n"
        "GOOGLE_API_KEY='fallback-google'\n",
        encoding="utf-8",
    )

    parsed = gcg.parse_env_file(str(secrets_file))
    assert parsed["GEMINI_API_KEY"] == "from-secrets-env"
    assert parsed["GOOGLE_API_KEY"] == "fallback-google"

    # Explicit env vars win over secrets.env
    monkeypatch.setenv("GEMINI_API_KEY", "from-process-env")
    monkeypatch.delenv("GOOGLE_API_KEY", raising=False)
    assert gcg.load_api_key(str(secrets_file)) == "from-process-env"

    # Falls back to secrets.env when env vars unset
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    assert gcg.load_api_key(str(secrets_file)) == "from-secrets-env"

    # HUB_DATA_DIR/secrets.env discovery
    data_dir = tmp_path / "custom_data"
    data_dir.mkdir()
    (data_dir / "secrets.env").write_text("GOOGLE_API_KEY=via-hub-data-dir\n", encoding="utf-8")
    monkeypatch.setenv("HUB_DATA_DIR", str(data_dir))
    monkeypatch.setattr(gcg, "_key_from_windows_user_env", lambda _name: "")
    assert gcg.load_api_key() == "via-hub-data-dir"

    # Missing key raises clean error without network call
    empty_env = tmp_path / "missing.env"
    assert gcg.load_api_key(str(empty_env)) == ""
    monkeypatch.setattr(gcg, "load_api_key", lambda secrets_env_path=None: "")
    with pytest.raises(RuntimeError, match="secrets.env"):
        gcg.generate_cuts({"transcript": [], "telemetry_events": []})


def test_compact_story_and_validate_cuts_payload() -> None:
    import generate_cuts_gemini as gcg

    story = {
        "metadata": {"session_dir": "/tmp/s", "video_path": "/tmp/v.mp4", "duration": 120},
        "highlight_clips": [{"file": "Backtrack_1.mp4", "offset_from_start_sec": 45.0}],
        "transcript": [
            {"start": 1.0, "end": 3.5, "text": "Hello dungeon", "words": [{"word": "Hello", "start": 1.0, "end": 1.5}]}
        ],
        "telemetry_events": [
            {"type": "ui_state", "video_time_sec": 1.0, "data": {"x": 1}},
            {"type": "buff_changed", "buff": "Barrier", "video_time_sec": 2.0},
            {"type": "game_log", "message": "You picked up: Ration", "video_time_sec": 3.0},
            {"type": "game_log", "message": "You defeated Goo!", "video_time_sec": 10.0},
            {"type": "boss_slain", "depth": 5, "video_time_sec": 10.5, "epoch_ms": 999},
        ],
    }
    compact = gcg.compact_story_for_api(story)
    assert "session_dir" not in compact["metadata"]
    assert "video_path" not in compact["metadata"]
    assert compact["transcript"] == [{"start": 1.0, "end": 3.5, "text": "Hello dungeon"}]
    types_kept = [e["type"] for e in compact["telemetry_events"]]
    assert types_kept == ["game_log", "boss_slain"]
    assert "epoch_ms" not in compact["telemetry_events"][1]

    raw = '```json\n{"cuts": [{"start_time_sec": 1.0, "end_time_sec": 12.345, "title": "Intro"}]}\n```'
    extracted = gcg._extract_json(raw)
    validated = gcg.validate_cuts_payload(extracted)
    assert validated["cuts"][0]["clip_index"] == 1
    assert validated["cuts"][0]["duration_sec"] == 11.35

    with pytest.raises(ValueError):
        gcg.validate_cuts_payload({"cuts": [{"start_time_sec": 10, "end_time_sec": 5}]})


# ---------------------------------------------------------------------------
# 3. Vocabulary & lexicon cleanup (game_vocab_utils.py)
# ---------------------------------------------------------------------------

def test_game_vocab_loads_and_corrects_transcript() -> None:
    import game_vocab_utils as gvu

    terms = gvu.load_vocabulary_terms()
    assert len(terms) > 20
    assert "Ring of Wealth" in terms

    transcript = [
        {
            "start": 0.0,
            "end": 2.0,
            "text": "Found a ring of wealth before yog-dzewa!",
            "words": [
                {"word": "Found", "start": 0.0, "end": 0.3},
                {"word": "yog-dzewa!", "start": 1.2, "end": 1.9},
            ],
        }
    ]
    fixed = gvu.correct_transcript_with_lexicon(transcript)
    assert "Ring of Wealth" in fixed[0]["text"]
    assert "Yog-Dzewa" in fixed[0]["text"]


# ---------------------------------------------------------------------------
# 4. Heuristics, speech-snap, XML generation & Resolve round-trip sync
# ---------------------------------------------------------------------------

def test_resolve_xml_and_sync_roundtrip(tmp_path: Path) -> None:
    import generate_resolve_xml as grx
    import process_stream as ps
    import sync_resolve_export as sre

    video_file = tmp_path / "master_vod.mp4"
    video_file.write_bytes(b"fake-mp4")

    story = {
        "metadata": {"video_path": str(video_file)},
        "highlight_clips": [{"file": "Backtrack_01.mp4", "offset_from_start_sec": 30.0}],
        "transcript": [
            {
                "start": 0.5,
                "end": 3.0,
                "text": "Let us clear the sewers!",
                "words": [
                    {"word": "Let", "start": 0.5, "end": 0.8},
                    {"word": "us", "start": 0.85, "end": 1.0},
                    {"word": "clear", "start": 1.05, "end": 1.4},
                    {"word": "the", "start": 1.45, "end": 1.6},
                    {"word": "sewers!", "start": 1.65, "end": 3.0},
                ],
            },
            {"start": 28.0, "end": 31.0, "text": "Huge backtrack moment!"},
            {"start": 295.0, "end": 302.0, "text": "Goo is down!"},
        ],
        "telemetry_events": [
            {"type": "boss_slain", "depth": 5, "video_time_sec": 300.0},
        ],
    }

    cuts, markers = grx.generate_cuts_from_story(story)
    assert len(cuts) >= 2
    assert any("Boss" in m["name"] for m in markers)

    xml_str = grx.create_fcp_xml(str(video_file), cuts, markers, fps=60)
    root = ET.fromstring(xml_str)
    assert root.tag == "xmeml"
    assert len(root.findall("sequence/media/audio/track")) == 4
    pathurl = root.findtext("sequence/media/video/track/clipitem/file/pathurl") or ""
    assert pathurl.startswith("file://localhost/")

    xml_path = tmp_path / "mycut.xml"
    xml_path.write_text(xml_str, encoding="utf-8")

    parsed_cuts, fps, tree = sre.parse_video_cuts(str(xml_path))
    assert fps == 60
    assert len(parsed_cuts) == len(cuts)

    remapped_markers = sre.build_markers(story, parsed_cuts, fps)
    assert remapped_markers

    marked_path = tmp_path / "mycut_marked.xml"
    sre.write_marked_xml(tree, remapped_markers, str(marked_path))
    marked_root = ET.fromstring(marked_path.read_text(encoding="utf-8"))
    assert len(marked_root.findall("sequence/marker")) == len(remapped_markers)

    caps_path = tmp_path / "captions.srt"
    cue_count = ps.write_timeline_captions_srt(story["transcript"], parsed_cuts, str(caps_path))
    assert cue_count >= 2
    assert "-->" in caps_path.read_text(encoding="utf-8")


# ---------------------------------------------------------------------------
# 5. Session resolution & time offset (process_stream.py)
# ---------------------------------------------------------------------------

def test_process_stream_session_resolution_and_offset(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    import process_stream as ps

    events = [
        {"type": "session_start", "video_time_sec": 5.0, "epoch_ms": 10000},
        {"type": "boss_slain", "video_time_sec": 25.0},
    ]
    shifted = ps.apply_video_time_offset(events, 2.5)
    assert shifted[0]["video_time_sec"] == 2.5
    assert shifted[1]["video_time_sec"] == 22.5

    telem_dir = tmp_path / "telemetry_logs"
    telem_dir.mkdir()
    videos_dir = tmp_path / "Videos"
    videos_dir.mkdir()
    sessions_dir = videos_dir / "Stream_Sessions"
    sessions_dir.mkdir()

    mp4 = videos_dir / "2026-12-13 12-00-00.mp4"
    mp4.write_bytes(b"mp4")
    telem = telem_dir / "telemetry_2026-12-13_12-00-00.jsonl"
    telem.write_text(json.dumps({"type": "session_start", "video_path": str(mp4)}) + "\n", encoding="utf-8")

    monkeypatch.setattr(ps, "TELEMETRY_DIR", str(telem_dir))
    monkeypatch.setattr(ps, "VIDEOS_DIR", str(videos_dir))
    monkeypatch.setattr(ps, "SESSIONS_ROOT", str(sessions_dir))

    resolved_vid, resolved_telem, warn = ps.resolve_session_inputs(None)
    assert resolved_vid == str(mp4)
    assert resolved_telem == str(telem)
    assert warn is None

    resolved_vid2, resolved_telem2, _ = ps.resolve_session_inputs(str(mp4))
    assert resolved_vid2 == str(mp4.resolve()) or os.path.samefile(resolved_vid2, mp4)
    assert os.path.samefile(resolved_telem2, telem)


# ---------------------------------------------------------------------------
# 6. Shorts subtitle generation (polish_shorts.py)
# ---------------------------------------------------------------------------

def test_polish_shorts_srt_and_ass_generation(tmp_path: Path) -> None:
    import polish_shorts as sh

    words = [
        {"word": "one", "start": 0.1, "end": 0.4},
        {"word": "two", "start": 0.45, "end": 0.8},
        {"word": "three", "start": 2.0, "end": 2.4},
    ]
    chunks = sh.chunk_words(words, max_words=4, max_gap_sec=0.5)
    assert len(chunks) == 2

    srt_path = tmp_path / "short.srt"
    ass_path = tmp_path / "short.ass"
    sh.generate_srt(chunks, str(srt_path))
    sh.generate_ass(chunks, str(ass_path))

    srt_text = srt_path.read_text(encoding="utf-8")
    ass_text = ass_path.read_text(encoding="utf-8")
    assert "ONE TWO" in srt_text
    assert "Dialogue:" in ass_text


# ---------------------------------------------------------------------------
# 7. Multi-run compile & preflight config (generate_multi_run_compile & check_stream_pipeline)
# ---------------------------------------------------------------------------

def test_multi_run_compile_xml_and_preflight_config(tmp_path: Path) -> None:
    import check_stream_pipeline as csp
    import generate_multi_run_compile as gmc

    v1 = tmp_path / "s1.mp4"
    v2 = tmp_path / "s2.mp4"
    v1.write_bytes(b"v1")
    v2.write_bytes(b"v2")

    raw_edl = {
        "cuts": [
            {"source_session": "s1", "start_time_sec": 0.0, "end_time_sec": 10.0, "title": "Open", "boss": True},
            {"source_session": "s2", "start_time_sec": 5.0, "end_time_sec": 15.0, "title": "Death 1", "death": True},
        ]
    }
    validated = gmc.validate_multi_cuts(raw_edl, {"s1", "s2"})
    markers = gmc.markers_from_cuts(validated["cuts"])
    assert any(m["color"] == "green" for m in markers)
    assert any(m["color"] == "red" for m in markers)

    xml_text = gmc.create_fcp_xml_multi(validated["cuts"], {"s1": str(v1), "s2": str(v2)}, markers, "Test Compile")
    root = ET.fromstring(xml_text)
    assert len(root.findall("sequence/media/video/track/clipitem")) == 2

    cfg_path = tmp_path / "config.json"
    cfg_path.write_text(json.dumps({"obs_ws_url": "ws://127.0.0.1:4499"}), encoding="utf-8")
    ports = csp.obs_ports_to_check(str(cfg_path))
    assert ports[0] == 4499
