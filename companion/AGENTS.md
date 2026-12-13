# SPD Companion 2.0 — Godot Agent Context (`companion/AGENTS.md`)

> See root [AGENTS.md](../AGENTS.md), [docs/V2_BLUEPRINT.md](../docs/V2_BLUEPRINT.md), and [docs/WIRE_CONTRACT.md](../docs/WIRE_CONTRACT.md) for the authoritative 2.0 architecture and exact JSON schemas.

## Purpose & 2.0 Topology

Godot 4 desktop companion for **Shattered Pixel Dungeon QoL** streaming, rendering both **Main (1920×1080)** and **Vertical (1080×1920)** overlay canvases plus unified **`CompanionAudio`** SFX playback.

### Strict 2.0 Networking Rules
- **Single connection:** `scripts/hub_client.gd` connects to **`ws://127.0.0.1:5000/ws/companion`** (auto-reconnecting, hydrating from immediate `state_sync`).
- **No other network/file listeners:** Do **NOT** connect Godot directly to Game WS (`:5001`), OBS WS (`:4455`), Streamer.bot UDP (`:5100`), Casterlabs KOI (`:8092`), Twitch/YouTube APIs, or poll HTTP endpoints / local `.txt` files (`spawn_result.txt`, `spend_disabled.txt`).
- **No secrets in Godot:** Never store Twitch/YouTube/OBS/Casterlabs credentials in `companion_settings.cfg` or `defaults/`.
- **Settings sync:** Hub SQLite (`companion_profiles`) is the single source of truth. **F2** sends `settings_update` / `profile_*` / `earnings_action` over `/ws/companion`, and applies inbound `settings_sync` live without race conditions.

## Audio (`CompanionAudio`)

- All stream SFX (`ShatterEvent1.mp3`, `fart-with-reverb.mp3`, `teleport.mp3`, alert chimes) are bundled under `companion/assets/sounds/`.
- `scripts/companion_audio.gd` plays sounds exclusively on inbound Hub `play_sfx` frames (`sound_id`, `volume_scale`, `force`) routed to the selected `AudioServer.output_device`.

## Windows Export & Rendering Rules

- **`export_presets.cfg`** MUST keep **`export_filter=all_resources`**. Textures are loaded dynamically (`load()`, string-built paths); *Export selected scenes only* breaks icons/sprites.
- Keep **embed PCK** enabled so the exported `.exe` is self-contained.
- **Exports belong in `companion/build/` (gitignored)** — never commit `.exe`, `.pck`, or `.godot/` files.
- If a release build renders blank/white in OBS Window Capture, check the **Transparent window** toggle in F2 settings.
- **GPU frame pacing:** Default `60` FPS cap (or `30`) keeps OBS compositing smooth without burning GPU.

## Vertical Companion Window (1080×1920)

- Second OS window titled **SPD Companion — Vertical** for OBS Window Capture (`CAP - COMP V`).
- Keep `display/window/subwindows/embed_subwindows=false` in `project.godot` (embedding draws vertical on top of Main and hides F2).
- Vertical window MUST keep `content_scale_size=1080×1920` and `CONTENT_SCALE_MODE_CANVAS_ITEMS`.
- Shared scene `scenes/stream_canvas.tscn` is instanced under both Main and `scenes/vertical_companion_window.tscn`; both canvases subscribe to `HubClient` signals.
- Hotkeys: **F2** Settings, **F3** Connection/status HUD, **F4** Toggle Vertical window.

## Placeable Chrome Boxes & SPD Art Assets

- Chrome styles in `SpdUiArt.CHROME_STYLE_*` match Java `Chrome.java`; assets live under `assets/ui_spd/chrome/`. Max **16** boxes per layout (`ui.chrome_boxes` and `ui_vertical.chrome_boxes`).
- `StatusPane` exp bar atlas (`assets/ui_spd/status_pane/status_pane.png`) mirrors `../core/src/main/assets/interfaces/status_pane.png` and `StatusPane.java`.
- Snapshot identification parsing reads `identification.potions` / `identification.scrolls` from Hub `game_snapshot` payloads; textures live under `assets/potions/`, `assets/scrolls/`, `assets/itemicons/`.
