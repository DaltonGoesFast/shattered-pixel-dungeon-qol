# Agent Workflow & Verification Rules (2.0)

- Classify non-trivial requests before editing: `explore | plan | build | live-fix | balance | upstream`.
- If the user says plan/explore only, do not edit files.
- State which subsystems you will touch before editing (`core/desktop`, `hub/`, `companion/`, `stack/`, `scripts/`, `tools/vod/`, `docs/`) and stay inside that fence.
- If the user is live / requests a hotfix: minimal diff only, no refactors or unrelated doc churn.
- Never commit or push unless explicitly requested by the user.
- End build/fix responses with: files touched, verification run, what to restart (Game / Stream Hub / Godot Companion / Streamer.bot / OBS), and any cross-system wire-contract risks.
