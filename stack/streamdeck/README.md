# Stream Deck 2.0 — Silent HTTP Button Map (`stack/streamdeck/`)

In **SPD Stream Ecosystem 2.0**, every Stream Deck button talks directly to the Stream Hub over **silent localhost HTTP** (`http://127.0.0.1:5000/api/streamdeck/*`), following [docs/WIRE_CONTRACT.md](../../docs/WIRE_CONTRACT.md) §5.

- **ZERO PowerShell / `cmd.exe` console flashes**
- **ZERO hardcoded paths** (`streamdeck_cost_free.ps1`, `streamdeck_give_item.bat`, etc. are permanently retired)
- **ZERO `.txt` duration or lock files** (`default_free_minutes`, `spend_enabled`, and active promos live in `runtime/data/hub.db`)

---

## 1. Recommended Stream Deck HTTP Plugin

Use any silent HTTP request plugin from the **Elgato Marketplace** (such as **API Ninja** or **Advanced HTTP Request** / **Website (GET/POST in background)**):

- **Method:** `POST` (or `GET` for `/api/streamdeck/state`)
- **URL:** `http://127.0.0.1:5000<path>`
- **Header:** `Content-Type: application/json`
- **Body:** Exact JSON from [buttons.json](buttons.json)

Every endpoint returns:
- Success (`HTTP 200`): `{"ok": true, "data": { ... }}`
- Error (`HTTP 400 / 404 / 503`): `{"ok": false, "error": "..."}`

---

## 2. Endpoint Reference

| Group | Method & Endpoint | Example Body |
|---|---|---|
| **State / Feedback** | `GET /api/streamdeck/state` | *(none)* |
| **Free Promo** | `POST /api/streamdeck/promo/free` | `{"cost_key": "cost_per_monster.rat", "minutes": null, "announce": false}` |
| **Default Promo Minutes** | `POST /api/streamdeck/promo/duration` | `{"minutes": 5}` |
| **Cancel All Promos** | `POST /api/streamdeck/promo/cancel-all` | `{}` |
| **Spend Control** | `POST /api/streamdeck/spend/toggle` (or `/on`, `/off`) | `{}` |
| **Companion Profile** | `POST /api/streamdeck/profile/{name}` | `{}` |
| **Companion Toggle** | `POST /api/streamdeck/companion/toggle` | `{"target": "starting_soon", "action": "toggle"}` (`starting_soon` \| `nine_challenge_deaths`) |
| **2× Points Timer** | `POST /api/streamdeck/double-points` | `{"action": "start", "minutes": 5}` (`start` \| `extend` \| `stop`) |
| **Companion SFX** | `POST /api/streamdeck/sfx` | `{"sound_id": "fard", "volume_scale": 1.0}` |
| **Debug Give Item** | `POST /api/streamdeck/debug/give` | `{"item": "PlateArmor", "quantity": 1, "level": 3}` |
| **Debug Actions** | `POST /api/streamdeck/debug/{action}` | `{}` or `{"level": 10}` / `{"depth": 6}` / `{"buff": "Haste", "duration": 50}` |

See [buttons.json](buttons.json) for the complete ready-to-copy catalog covering all 20 standard commands, all 24 monsters, all 7 canonical SFX IDs, profiles, 2× points, spend toggles, and all 10 debug actions (`heal-all`, `give-bags`, `identify-all`, `reveal-map`, `goto-stairs-down`, `goto-stairs-up`, `set-level`, `goto-floor`, `buff`, `debuff`).

---

## 3. Quick Smoke Test (PowerShell)

While Stream Hub is running, test any button endpoint directly:

```powershell
Invoke-RestMethod -Uri 'http://127.0.0.1:5000/api/streamdeck/state' -Method GET
Invoke-RestMethod -Uri 'http://127.0.0.1:5000/api/streamdeck/promo/free' -Method POST -ContentType 'application/json' -Body '{"cost_key":"cost_per_monster.rat","minutes":5,"announce":false}'
```
