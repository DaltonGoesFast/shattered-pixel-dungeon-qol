---
name: spd-game-mod
description: >-
  Use this skill when working on the Shattered Pixel Dungeon Java mod (core/,
  desktop/, android/, ios/), StreamingServer.java (:5001), StreamingCommandHandler.java,
  in-game QoL features, settings (SPDSettings/WndSettings), UI, actors/mobs,
  Play Along client code, or Gradle builds and releases.
---

# Shattered Pixel Dungeon Java Mod (`core/`, `desktop/`, `android/`, `ios/`)

LibGDX Java mod for **Shattered Pixel Dungeon QoL** with a local WebSocket streaming bridge (`ws://127.0.0.1:5001`) driven by Stream Hub. See [docs/WIRE_CONTRACT.md](../../docs/WIRE_CONTRACT.md) §4 for the Game WS schema.

## Scope & Entry-Point File Map

- **`core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/`** — Main game logic, QoL features, Play Along, and command handlers:
  - `SPDSettings.java` — Settings keys and getters/setters.
  - `windows/WndSettings.java` — In-game settings UI.
  - `ui/` — HUD and UI components.
  - `actors/` — Hero, mobs, buffs, and turn/combat actors.
  - `desktop/StreamingCommandHandler.java` — Dispatches inbound Hub streaming commands (spawns, buffs, heals, debug actions, etc.).
  - `desktop/StreamerBuffResolver.java` — Maps Hub buff/debuff names to SPD buff classes.
- **`core/src/main/assets/messages/`** — Localized `.properties` bundles (including `core/src/main/assets/messages/windows/windows.properties` for settings UI strings).
- **`desktop/src/main/java/com/shatteredpixel/shatteredpixeldungeon/desktop/`**:
  - `StreamingServer.java` — Local WebSocket server on `:5001`.
  - `StreamingBootstrapper.java` — Initializes streaming bridge on desktop startup.
  - `BroadcastPresenter.java` — Formats/presents in-game broadcast overlays/messages.
  - `DesktopLauncher.java` — Desktop entry point.
- **`SPD-classes/`** — Upstream LibGDX/SPD engine base classes (keep untouched for clean `upstream` merges).
- **`android/`, `ios/`** — Mobile platform launchers/manifests/Gradle modules.

## Wire Contract Slice (`docs/WIRE_CONTRACT.md` §4)

- **Transport:** Flat JSON messages over `ws://127.0.0.1:5001` (Hub connects as client via `hub/app/bridges/game_ws.py`).
- **Hub → Game:** Flat JSON commands (`action`/command type, parameters, and Hub-generated `request_id`).
- **Game → Hub:** `GameStateSnapshot` relayed ~1 Hz or on state change (`depth`, `seed`, `hero`, `challenges`, `pacts`, `talents`, `identification.potions`, `identification.scrolls`, etc.), plus `command_pending` and `command_result` frames.

## Subsystem Invariants & Footguns

- **Echo `request_id`:** Every Game WS command handled by `StreamingServer.java` / `StreamingCommandHandler.java` must honor and echo `request_id` on `command_pending` and `command_result` per `docs/WIRE_CONTRACT.md`.
- **Keep `SPD-classes/` untouched:** Preserve clean merges from `upstream` (`00-Evan/shattered-pixel-dungeon.git`). Put mod/streaming code in `core/` or `desktop/`.
- **Settings & localization conventions:**
  - Package convention: `com.shatteredpixel.shatteredpixeldungeon.*`.
  - Add new settings via `SPDSettings.java` + `WndSettings.java` + `core/src/main/assets/messages/windows/windows.properties`.
  - Always use `Messages.get()` for user-facing text and add keys to `*.properties` under `core/src/main/assets/messages/`.
- **No secrets or keystores in Git:** Never commit Android signing keystores, local passwords, or machine-specific paths.
- **No file/UDP bridges:** Never add UDP `:5100` or `.txt` file polling; all live communication flows through `StreamingServer.java` (`:5001`).

## Verify & Restart

- **Compile Java modules (Gradle):**
  ```powershell
  .\gradlew.bat :core:compileJava :desktop:compileJava
  ```
- **Package distribution (when building release binaries):** `.\gradlew.bat :desktop:dist` or `.\gradlew.bat :android:assembleRelease`
- **Launch / Smoke test:** Run `launch-game.bat` (with Stream Hub running) and confirm Hub reports `game_connected: true`.
- **What to restart:** Restart the **Game** (`launch-game.bat`). Stream Hub (`game_ws.py`) automatically reconnects to `:5001`.
