# GitHub release builds

Build **desktop JAR**, **Windows app folder (`.exe`)**, and **signed Android APK** from this repo. Version numbers live in the root [`build.gradle`](../build.gradle) (`appVersionName`, `appVersionCode`).

**Quick index:** [README.md](../README.md) · [Quickstart](QUICKSTART.md) · [Architecture](ARCHITECTURE.md) · [Commands](COMMANDS.md)

---

## Prerequisites

| Platform | Requirement |
|----------|-------------|
| **All** | JDK **21** (or 17+) on `PATH`; repo cloned |
| **Desktop JAR / EXE** | Windows 10+ to build the Windows `.exe` (jpackage is OS-specific) |
| **Android APK** | Android SDK via [Android Studio](https://developer.android.com/studio); `local.properties` with `sdk.dir=...` |
| **Signed APK** | `android/keystore.properties` (copy from [`keystore.properties.example`](../android/keystore.properties.example)) — **never commit** |

Bump before each public release:

```gradle
// build.gradle (allprojects.ext)
appVersionCode = 895   // must increase for each Play sideload update
appVersionName = '3.3.8'
```

---

## One-command packaging (Windows)

From repo root (PowerShell):

```powershell
.\scripts\package-release.ps1
```

This runs Gradle, then copies artifacts into **`release/`** (gitignored):

| Output | Source |
|--------|--------|
| `JAVA-Shattered-Pixel-Dungeon-QoL-<ver>.jar` | `desktop/build/libs/desktop-<ver>.jar` |
| `WINDOWS-Shattered-Pixel-Dungeon-QoL-<ver>-x64.zip` | `desktop/build/jpackage/Shattered Pixel Dungeon QoL/` |
| `ANDROID-Shattered-Pixel-Dungeon-QoL-<ver>.apk` | `android/build/outputs/apk/release/android-release.apk` |

Options:

```powershell
.\scripts\package-release.ps1 -SkipAndroid          # desktop only
.\scripts\package-release.ps1 -SkipJpackage       # JAR + APK only (faster)
```

---

## Manual Gradle commands

```powershell
# Desktop fat JAR (needs Java installed to run)
.\gradlew.bat desktop:release

# Windows portable folder + bundled JRE (no Java install for players)
.\gradlew.bat desktop:jpackageImage

# Signed release APK (requires android/keystore.properties)
.\gradlew.bat android:assembleRelease
```

**Outputs**

- JAR: `desktop/build/libs/desktop-<appVersionName>.jar`
- EXE: `desktop/build/jpackage/Shattered Pixel Dungeon QoL/Shattered Pixel Dungeon QoL.exe` (zip the whole folder for GitHub)
- APK: `android/build/outputs/apk/release/android-release.apk`

Run the desktop JAR:

```powershell
java -jar "desktop\build\libs\desktop-3.3.7.jar"
```

Enable **Settings → Streaming** in-game for chat integration; Android builds do not include the overlay server.

---

## GitHub Releases (upload)

1. Tag the commit: `git tag v3.3.7` && `git push origin v3.3.7`
2. Run `.\scripts\package-release.ps1` locally (or use the **Build release** workflow).
3. On GitHub: **Releases → Draft new release** → choose tag `v3.3.7`
4. Attach from `release/`:
   - **JAR** — players with Java 21+
   - **windows-x64.zip** — extract and run the `.exe`
   - **android.apk** — sideload (same signing key for updates)
5. Paste viewer-facing notes from [docs/COMMANDS.md](COMMANDS.md) / [COMMANDS.md](../COMMANDS.md).

**CI:** [.github/workflows/build-release.yml](../.github/workflows/build-release.yml) builds on tag push or manual dispatch. Configure Android signing secrets (below) for APK in CI.

### Names the in-game update checker expects

Release builds ask GitHub once per launch (Settings → Data → **Check for updates**, on by default). The check reads `https://api.github.com/repos/DaltonGoesFast/shattered-pixel-dungeon-qol/releases` and compares each release **tag** to the running `appVersionName`.

A tag `v4.0.2-QoL-8` matches a build whose version is `4.0.2-QoL-8` (a trailing `-INDEV` is ignored). Newer means a higher `major.minor.patch`, or the same base version with a higher `-QoL-N` counter. A tag with no `-QoL-N` has counter 0, so `v4.0.3` is newer than `4.0.2-QoL-8`, and `v4.0.2` is not. Releases marked pre-release on GitHub are skipped unless **Include beta updates** is on. Offline failures are ignored.

Attach assets with these names, where `<ver>` is the version without the leading `v` (`4.0.2-QoL-8`):

| Platform | Asset name |
|----------|------------|
| Android | `ANDROID-Shattered-Pixel-Dungeon-QoL-<ver>.apk` |
| Windows | `WINDOWS-Shattered-Pixel-Dungeon-QoL-<ver>-x64.zip` |
| Desktop (Java) | `JAVA-Shattered-Pixel-Dungeon-QoL-<ver>.jar` |

Android downloads that APK and opens the system installer (or the release page if install permission or the download fails). Desktop opens the Windows zip or the jar in the browser and does not replace a running jar. If the exact name is missing, any `.apk` is used on Android, a zip whose name contains `windows` (or else a `.jar`) on Windows, and any `.jar` on other desktops. Otherwise the release page is opened.

---

## GitHub Actions secrets (optional APK in CI)

| Secret | Value |
|--------|--------|
| `ANDROID_KEYSTORE_BASE64` | Base64 of your `.jks` / keystore file |
| `ANDROID_KEYSTORE_PASSWORD` | Store password |
| `ANDROID_KEY_ALIAS` | Key alias |
| `ANDROID_KEY_PASSWORD` | Key password |

Without these, the workflow still produces **JAR + Windows zip** on `windows-latest`.

---

## Troubleshooting

| Issue | Fix |
|-------|-----|
| `Release signing requires android/keystore.properties` | Copy example file and fill in paths/passwords |
| `SDK location not found` | Create `local.properties`: `sdk.dir=<path-to-android-sdk>` (escaped backslashes on Windows) |
| jpackage succeeds but no `.exe` | Open `desktop/build/jpackage/Shattered Pixel Dungeon QoL/`; zip entire folder |
| APK install blocked | Enable “Install unknown apps”; keep the same keystore for updates |
| Gradle OOM | Already set `-Xmx2048m` in `gradle.properties`; close other apps |

---

## License

GPLv3 — ship source with binaries. This repo satisfies that; link to your GitHub repo in release notes.
