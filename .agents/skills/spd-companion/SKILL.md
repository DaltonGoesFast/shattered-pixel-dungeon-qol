---
name: spd-companion
description: >-
  Use this skill when working on the Godot 4 Companion (companion/), Main (1920x1080)
  or Vertical (1080x1920) overlay canvases, hub_client.gd, CompanionAudio SFX playback,
  F2 settings (settings_v2), alerts/toasts, HUD panels (bestiary, talents, identification,
  viewer counts, earnings, promos, summon march), or Godot Windows .exe exports.
---

# SPD Companion 2.0 (`companion/`)

Godot 4 desktop companion rendering **Main (1920x1080)** and **Vertical (1080x1920)** overlay canvases plus unified **`CompanionAudio`** SFX playback. See [companion/AGENTS.md](../../companion/AGENTS.md) and [docs/WIRE_CONTRACT.md](../../docs/WIRE_CONTRACT.md) §1 for full schemas.

## Scope & Entry-Point File Map

- `companion/project.godot` — Project config (`embed_subwindows=false`, autoloads, display settings).
- `companion/export_presets.cfg` — Windows export config (`export_filter=all_resources`, embed PCK).
- **Scenes (`companion/scenes/`):**
  - `main.tscn` — Main 1920x1080 window hosting `stream_canvas.tscn`.
  - `vertical_companion_window.tscn` — Separate 1080x1920 OS window (`SPD Companion — Vertical`) for OBS Window Capture (`CAP - COMP V`).
  - `stream_canvas.tscn` — Shared overlay canvas instanced in both Main and Vertical.
  - `settings_window_v2.tscn` — F2 Settings UI (plus legacy `settings_window.tscn`).
  - `summon_march_unit.tscn` — Animated unit scene for summon march alerts.
- **Core Scripts (`companion/scripts/`):**
  - `hub_client.gd` — Single WebSocket client to `ws://127.0.0.1:5000/ws/companion` (auto-reconnects, emits typed signals to both canvases).
  - `companion_audio.gd` — Plays bundled `companion/assets/sounds/` clips on Hub `play_sfx` frames.
  - `companion_config.gd` & `ui_layout_data.gd` — Live settings cache and layout data synced with Hub SQLite.
  - `main.gd`, `vertical_companion_window.gd`, `stream_canvas.gd` — Window lifecycle, hotkeys, and canvas wiring.
  - `settings_v2/` (`settings_window_v2.gd`, `settings_v2_ui.gd`, `settings_v2_theme.gd`, `pages_canvas.gd`, `pages_hud.gd`, `pages_toasts.gd`, `pages_complex.gd`, `pages_system.gd`) — Modular F2 settings pages.
- **HUDs, Overlays & State (`companion/scripts/`):**
  - Alerts/Toasts: `alert_presenter.gd`, `paid_notice_overlay.gd`, `first_words_overlay.gd`, `tip_toast_presenter.gd`, `summon_march_controller.gd`, `summon_march_registry.gd`, `summon_march_unit.gd`.
  - HUD Panels: `bestiary_hud.gd`, `talents_hud.gd`, `identification_overlay.gd`, `viewer_counts_panel.gd`, `viewer_counts_state.gd`, `earnings_widget.gd`, `earnings_state.gd`, `free_promos_panel.gd`, `free_promos_state.gd`, `double_points_panel.gd`, `double_points_state.gd`, `nine_challenge_deaths_panel.gd`, `nine_challenge_deaths_state.gd`, `spend_indicator.gd`, `starting_soon_banner.gd`, `hud_status.gd`.
  - SPD Art & Chrome: `spd_ui_art.gd`, `placeable_chrome_boxes.gd`, `companion_item_icons.gd`, `mob_command_art.gd`, `scroll_command_art.gd`, `live_water_background.gd`, `live_water_art.gd`, `title_backdrop.gd`.

## Wire Contract Slice (`docs/WIRE_CONTRACT.md` §1)

All messages use the `v: 2` JSON envelope (`{"v": 2, "type": "...", "ts": ..., "payload": {...}}`) over `ws://127.0.0.1:5000/ws/companion`:

- **Hub → Godot:** `state_sync` (immediate full hydration on connect), `connection_status`, `game_snapshot`, `command_pending`, `command_result`, `play_sfx`, `paid_notice`, `welcome_toast`, `tip_toast`, `bestiary_update`, `summon_march`, `earnings_update`, `viewer_counts`, `obs_scene_changed`, `settings_sync`, `promo_state`, `spend_state`, `counters_update`, `ping`/`pong`, `error`.
- **Godot → Hub:** `settings_update`, `profile_select` / `profile_save` / `profile_delete`, `earnings_action`, `ping`.

## Subsystem Invariants & Footguns

- **Single wire only:** `companion/scripts/hub_client.gd` is the only network client. Never connect Godot directly to Game WS (`:5001`), OBS WS (`:4455`), Casterlabs (`:8092`), Twitch/YouTube APIs, UDP `:5100`, or poll HTTP/local `.txt` files.
- **Hub owns settings:** Hub SQLite (`companion_profiles`) is the single source of truth. F2 sends `settings_update` / `profile_*` / `earnings_action` and applies inbound `settings_sync` live.
- **No secrets in Godot:** Never store credentials in `companion_settings.cfg` or defaults.
- **Audio ownership:** All stream SFX live under `companion/assets/sounds/` and play only via `companion_audio.gd` on Hub `play_sfx` (`sound_id`, `volume_scale`, `force`) routed to `AudioServer.output_device`.
- **Vertical window config:** Keep `display/window/subwindows/embed_subwindows=false` in `companion/project.godot` (embedding hides F2 and draws vertical over Main) and keep `content_scale_size=1080x1920` with `CONTENT_SCALE_MODE_CANVAS_ITEMS`.
- **Windows export rules:** `companion/export_presets.cfg` must keep `export_filter=all_resources` (dynamic `load()` paths break otherwise) and embed PCK enabled. Export artifacts go into gitignored `companion/build/` — never commit `.exe`, `.pck`, or `.godot/`.
- **Chrome boxes & hotkeys:** Max 16 boxes per layout (`ui.chrome_boxes`, `ui_vertical.chrome_boxes`). Hotkeys: **F2** Settings, **F3** Connection/status HUD, **F4** Toggle Vertical window. If OBS Window Capture renders blank/white, check the **Transparent window** toggle in F2.

## Verify & Restart

- **Syntax / Headless check (if Godot CLI is on PATH):** Run `godot --headless --path companion --quit` to verify scenes and GDScript parse cleanly without errors.
- **Launch / Smoke test:** Run `launch-companion.bat` (with Stream Hub running on `127.0.0.1:5000`) and verify `state_sync` hydration, F2 live sync, and F4 Vertical window toggle.
- **What to restart:** Restart **Godot Companion** after GDScript/scene changes (and re-check **OBS Window Capture** if window title or transparency settings changed).
