<div align="center">

<img src="docs/icon.png" width="120" alt="Morphe Download Helper Desktop icon">

# Morphe Download Helper Desktop

**Find it. Verify it. Hand it to Morphe Desktop.**

**Developed by [GeneralZyonix](https://github.com/GeneralZyonix)**

[![Version](https://img.shields.io/badge/version-0.3.0-8b5cf6?style=for-the-badge)](https://github.com/GeneralZyonix/morphe-download-helper-desktop/releases/latest)
[![Java](https://img.shields.io/badge/Java-17%2B-orange?style=for-the-badge)](https://adoptium.net/)
[![Platforms](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-4f46e5?style=for-the-badge)](#-installation)

[![Status](https://img.shields.io/badge/status-public%20release-22c55e?style=flat-square)](#)
[![Morphe Desktop](https://img.shields.io/badge/Morphe%20Desktop-PR%20%23507-0ea5e9?style=flat-square)](https://github.com/MorpheApp/morphe-desktop/pull/507)
[![License](https://img.shields.io/badge/license-MIT-64748b?style=flat-square)](LICENSE)

</div>

> [!WARNING]
> **Unofficial community project.** This project is not affiliated with, endorsed
> by, or maintained by the Morphe project. Morphe ships no helper of its own.

> [!NOTE]
> **Morphe Desktop support:** requires a Morphe Desktop build with external
> download-helper support (upstream PR
> [#507](https://github.com/MorpheApp/morphe-desktop/pull/507)). The helper is a
> standalone JAR and does not patch or install apps itself.

![Morphe Download Helper Desktop window](docs/app-window.png)

## ✨ What it does

| ✅ It does | ❌ It does not |
| --- | --- |
| Finds original APKs from ten configurable sources | Patch, modify, or repackage apps |
| Verifies package, version, versionCode, minSdk, ABI, and archive type before hand-off | Install apps on a phone or emulator |
| Supports **APK**, **XAPK**, **APKS**, and **APKM** | Upload or share your files with third parties |
| Reuses validated downloads with a configurable local cache | Replace Morphe Desktop or its patch engine |
| Opens Chrome/Edge lazily for Cloudflare verification when a source needs it | Require Android Studio, Android SDK, or a phone |
| Keeps detailed, share-safe logs with tokens and paths redacted | Include ads, telemetry, or account sign-in |

## 📦 Supported sources

| Source | Direct / API | Browser fallback | Status | Notes |
| --- | :---: | :---: | :---: | --- |
| **Manual link** | ✅ | ✅ | ✅ Supported | Direct file URLs, supported store pages, and extensionless redirect URLs such as `telegram.org/dl/android/apk` |
| **Morphe link & resolver** | ✅ | ✅ | ✅ Supported | Uses the request's `webSearchUrl` and `api.morphe.software` resolver |
| **APKMirror** | ✅ | ✅ | ✅ Supported | Fast same-origin page fetches after browser clearance |
| **APKPure** | ✅ | ✅ | ✅ Supported | API/direct endpoints plus browser page fallback; direct links filtered by package |
| **APKCube** | — | ✅ | ✅ Supported | Desktop browser flow: auto hold + Turnstile + final bundle download; verified live |
| **Uptodown** | ✅ | ⚠️ | ⚠️ API verified / manual fallback | Mobile API is the fast default. Browser Turnstile fallback needs manual completion and has not been live-verified with a failing-API app |
| **Aptoide** | ✅ | — | ✅ Supported | Public API versions, exact version codes, MD5 verification |
| **Appteka** | ✅ | — | ✅ Supported | Search/app pages, older versions, SHA-1 verification |
| **F-Droid** | ✅ | — | ✅ Supported | Official package API |
| **GitHub / GitLab / Gitea** | ✅ | ⚠️ | ✅ Supported | Release assets; automatic GitHub discovery needs a version and is rate-limited unless a token is set |

Sources are tried **top to bottom** in the order you choose under **Sources**.
Headless requests run first; if a source needs human verification, the helper
opens the browser at that point instead of waiting for every later source.

## 📥 Installation

Grab the latest files from the
[**Releases**](https://github.com/GeneralZyonix/morphe-download-helper-desktop/releases/latest) page:

- **`MorpheDownloadHelperDesktop-v0.3.0-package.zip`** — ready-to-run folder
  containing the JAR, Windows/macOS/Linux launchers, README, CHANGELOG, and LICENSE
- **`MorpheDownloadHelperDesktop-v0.3.0.jar`** — the standalone helper JAR
- **`SHA256SUMS.txt`** — SHA-256 checksums for both downloads

**Requirements:** Java 17 or newer ([Adoptium](https://adoptium.net/) recommended),
and a Morphe Desktop build with download-helper support.

### Launch

| Platform | How |
| --- | --- |
| 🪟 **Windows** | Extract the package and double-click `Start-Morphe-Download-Helper.bat` |
| 🍎 **macOS** | Extract the package and double-click `Start-Morphe-Download-Helper.command` (right-click → Open if blocked) |
| 🐧 **Linux** | Run `./start-morphe-download-helper.sh` |
| ☕ **Any platform** | `java -jar MorpheDownloadHelperDesktop-v0.3.0.jar` |

### Register with Morphe Desktop

1. Open the helper window.
2. Click **Register helper** on the **Home** tab. Settings stay locked until the
   helper is registered.
3. Open Morphe Desktop → **Settings → System → APK download helpers**, click
   **Rescan** if needed, and **Trust** the helper.

For headless setups, `java -jar MorpheDownloadHelperDesktop-v0.3.0.jar --register`
does the same thing. Registration is written to Morphe's per-user helper folder
(`%APPDATA%\Morphe\download-helpers\` on Windows).

## 🖥️ The app

A modern, high-DPI tabbed window with auto-save and no separate Save button:

| Tab | What you find |
| --- | --- |
| 🏠 **Home** | Registration status, active source/cache summary, and quick actions: Install or update app dialog (folder picker + Check for updates shortcut), Inspect APK, View log, Source status, Desktop shortcut, Open data folder, Back up / Import / Reset settings |
| 🔀 **Sources** | Complete scrollable list of sources with enable checkboxes and up/down order arrows |
| ⬇️ **Downloads** | Multi-connection downloads, parallel connection count (2–8), browser verification toggle, and local cache settings |
| ⚙️ **Settings** | Unified auto-saving page: Appearance/themes, Language, VirusTotal (opt-in), Manual links, GitHub token/pinned repos, and Installation folder |

### ✅ Included features

- 🎨 **Appearance:** Dark, AMOLED, Light, System; 13 accent presets; custom
  `#RRGGBB` base colour; surface tinting; applies immediately
- 🌍 **Languages:** System, English, Nederlands, Deutsch, Français, Español
- 📦 **Installer & updater:** per-user or custom install folder, platform
  launchers, desktop shortcut, GitHub release check with `SHA256SUMS.txt` verification
- 🔍 **Inspect APK:** package/version/versionCode/minSdk, MD5/SHA-1/SHA-256,
  signature status, signer certificate SHA-256, algorithm, validity dates
- 🛡️ **VirusTotal (opt-in):** SHA-256 lookup after download; optional upload of
  unknown files up to the 32 MB public API limit; never blocks a download
- 🔗 **Manual links:** one URL per line, including direct, extensionless, and
  redirecting URLs
- 🐙 **GitHub options:** optional API token (stored locally, never logged) and
  pinned `owner/repo` repositories searched before discovery
- 📋 **Sanitized logs:** environment/request/settings snapshots, source timings,
  HTTP/browser steps, cache decisions, validation metadata and checksums; home
  paths, tokens, keys, and cookies are redacted before writing
- ⚡ **Smart downloads:** segmented HTTP Range downloads for large files,
  validated cache reuse, and password-safe settings storage

## ⚠️ Known limitations

- ⚠️ **Uptodown browser fallback:** the mobile API path works, but the visible
  browser Turnstile fallback needs a manual check/download and is not yet fully
  live-verified with an app whose API path fails.
- ⚠️ **Interactive challenges:** Cloudflare/Turnstile pages may ask you to
  complete a check in the browser window.
- ⚠️ **APKCube:** the automated flow depends on APKCube's current dialogs and
  selectors; a site redesign may require updates.
- ⚠️ **GitHub discovery:** automatic search requires a requested version and is
  subject to GitHub API rate limits unless a token is configured.
- ⚠️ **macOS/Linux live checks:** Windows launchers/shortcuts were live-tested;
  macOS/Linux launchers are built and unit-tested but still need live verification
  on those systems.
- ⚠️ **VirusTotal live API:** end-to-end behavior is verified with a mock server;
  live lookups need your own free VirusTotal API key.
- ⚠️ **Updates:** installing an update places a new JAR side by side; restart the
  helper to use it.
- ❌ **Not a patcher:** Morphe Desktop performs patching; this helper only
  downloads and validates the original APK.
- ❌ **Morphe PR dependency:** official Morphe Desktop builds do not include
  helper support until PR #507 is merged.

## 🔒 Privacy

- Settings and API keys live only in your local helper data folder
  (`settings.json`); nothing is sent anywhere except the download sources you
  enable and optional VirusTotal checks.
- Logs are written locally under `logs/helper.log`; copied/saved logs redact home
  paths, URL tokens/keys/signatures, and Authorization/Cookie values.
- No telemetry, analytics, or automatic crash reporting.

## 🛠️ Build & test

Requires JDK 17 or 21 (tested with JDK 21 and the included Gradle 8.9 wrapper):

```bash
./gradlew test
./gradlew fatJar
```

The runnable JAR is written to `build/libs/MorpheDownloadHelperDesktop-v0.3.0.jar`.
The test suite covers 78 tests across request parsing, protocol/registration,
validation, cache, segmented HTTP downloads, sources, manual redirect links,
localization parity, icon assets, VirusTotal, installer/updater, signature
inspection, and shortcut creation. See
[docs/TEST_REPORT.md](docs/TEST_REPORT.md) for the live validation matrix,
[CHANGELOG.md](CHANGELOG.md) for release notes, and
[docs/ANDROID_SYNC.md](docs/ANDROID_SYNC.md) for keeping shared parsers in sync
with the Android helper.

## 🔗 Community & links

| Link | Description |
| --- | --- |
| 👤 [GeneralZyonix on GitHub](https://github.com/GeneralZyonix) | Developer profile |
| 💻 [Desktop GitHub](https://github.com/GeneralZyonix/morphe-download-helper-desktop) | This desktop helper's source, issues, and releases |
| 🤖 [Android GitHub](https://github.com/GeneralZyonix/morphe-download-helper) | The companion Android helper |
| 💬 [Reddit post](https://www.reddit.com/r/MorpheApp/comments/1xjmnf3/i_made_an_helper_that_fetches_the_right_apk_for/) | Announcement and community discussion on r/MorpheApp |

The app's **Settings → About & links** card and the Home footer also include
these links, plus the **Developed by GeneralZyonix** credit.

## 📄 License

MIT — see [LICENSE](LICENSE).
