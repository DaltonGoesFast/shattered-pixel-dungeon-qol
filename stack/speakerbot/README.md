# Speaker.bot 2.0 Setup (`stack/speakerbot/`)

In **SPD Stream Ecosystem 2.0**, **all Text-to-Speech (TTS)** is orchestrated by the Stream Hub (`tts_speak` over `/ws/streamerbot`) and spoken by **Speaker.bot** via Streamer.bot's native Speaker.bot integration.

Because Hub owns TTS routing, Speaker.bot can speak for **any** stream event — including Twitch cheers/subs, YouTube Super Chats/memberships, **TikTok gifts** (from Casterlabs KOI), Stream Deck announced promos, and Bestiary milestones.

> **SFX vs. TTS ownership:** All sound effects (`!fard`, `!summon`, shatter, teleport, chimes) live in `companion/assets/sounds/` and play through Godot `CompanionAudio` — do **not** route SFX through Speaker.bot or Streamer.bot.

---

## 1. Portable Installation

1. Download the portable Windows `.zip` of **Speaker.bot** from <https://speaker.bot/get-started/installation> (or <https://streamer.bot/downloads>).
2. Extract it into gitignored `runtime/speakerbot/` so `runtime/speakerbot/Speaker.bot.exe` exists.
3. `scripts/launch-stream.ps1` launches `runtime/speakerbot/Speaker.bot.exe` automatically as part of the rig.

---

## 2. Connect Speaker.bot to Streamer.bot

1. In **Speaker.bot**:
   - Open **Settings → WebSocket Server** (or **Integrations → Streamer.bot**).
   - Enable the local server on `127.0.0.1:7580` (endpoint `/`).
   - Select your preferred audio output device (virtual audio cable / OBS audio capture).
2. In **Streamer.bot**:
   - Open **Integrations → Speaker.bot**.
   - Set Host = `127.0.0.1`, Port = `7580`, Endpoint = `/`.
   - Enable **Auto Connect** and **Auto Reconnect**.

---

## 3. Configure Voice Aliases (`voice_presets.json`)

Use [voice_presets.json](voice_presets.json) as your sanitized blueprint for creating voice aliases inside Speaker.bot (**Settings → Voice Aliases**):

| Alias | Used When | Notes |
|---|---|---|
| `Default` *(required)* | Hub sends `tts_speak` with `voice_alias: null` or `"Default"` | Primary fallback for all Hub TTS |
| `Alert` *(optional)* | Hub sends `voice_alias: "Alert"` | High-priority Super Chat / donation callouts |
| `TikTok` *(optional)* | Hub sends `voice_alias: "TikTok"` | TikTok gifts from Casterlabs KOI |
| `Promo` *(optional)* | Hub sends `voice_alias: "Promo"` | Stream Deck announced free promos / 2× points |
| `Milestone` *(optional)* | Hub sends `voice_alias: "Milestone"` | Bestiary level-up / Shatter Event / goal milestones |

> **Zero secrets in Git:** If you later enable cloud TTS engines (Azure, ElevenLabs, Google Cloud, Amazon Polly) inside Speaker.bot, keep those API keys exclusively inside `runtime/speakerbot/data/` (gitignored). Never commit cloud TTS keys to `stack/speakerbot/`.

---

## 4. Verify End-to-End TTS

1. Start the rig with `scripts/launch-stream.ps1`.
2. Open the Hub Admin UI at `http://127.0.0.1:5000/points-config` → **Simulator** tab.
3. Inject a simulated `donation_event` (`superchat` or `koi_gift`).
4. Confirm Streamer.bot's `SPD2 - Hub Outbound Executor` logs `TtsSpeak` and Speaker.bot speaks the message aloud.
