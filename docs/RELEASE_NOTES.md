<div align="center">

<img src="https://raw.githubusercontent.com/GeneralZyonix/morphe-download-helper-desktop/main/docs/icon.png" width="110" alt="Morphe Download Helper Desktop icon">

# 🚀 Morphe Download Helper Desktop v0.2.0

**First public release — find it, verify it, hand it to Morphe Desktop.**

[![Java](https://img.shields.io/badge/Java-17%2B-orange?style=flat-square)](https://adoptium.net/)
[![Platforms](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-4f46e5?style=flat-square)](#-downloads)
[![Morphe Desktop](https://img.shields.io/badge/Morphe%20Desktop-PR%20%23507-0ea5e9?style=flat-square)](https://github.com/MorpheApp/morphe-desktop/pull/507)

</div>

> [!WARNING]
> **Unofficial community project.** Not affiliated with, endorsed by, or maintained by the Morphe project.
> Requires a Morphe Desktop build with external download-helper support (upstream PR [#507](https://github.com/MorpheApp/morphe-desktop/pull/507)).

![Morphe Download Helper Desktop window](https://raw.githubusercontent.com/GeneralZyonix/morphe-download-helper-desktop/main/docs/app-window.png)

## ✨ Highlights

- 🎨 **Modern tabbed desktop UI** — Home, Sources, Downloads, and Settings, with high-DPI rendering, a clean vector-style transparent logo, crisp LCD-antialiased text, smoother rounded borders, readable tabs, scrollable source list, and responsive layouts with no right-side clipping.
- 💾 **Auto-save everywhere** — every toggle, chip, text edit, and folder choice saves automatically. No Save settings button.
- 📁 **Install folder picker** — choose a custom install location in Settings → Installation or when installing/updating the app.
- ⚡ **APKCube fixed end-to-end** — desktop browser flow removes Turnstile error `600010`, handles the verification hold with realistic pointer movement, waits for Turnstile, and clicks the final **APKS downloaden** bundle button. Verified live with a fresh browser profile in ~14 seconds.
- ⏩ **Lazy browser fallback** — Chrome/Edge opens only when the current source actually needs verification, not after every later source.
- 🔗 **Manual redirect links fixed** — extensionless/redirecting URLs such as `https://telegram.org/dl/android/apk` are downloaded directly and validated; unsupported-host and misleading browser-verification errors are gone.
- 🛡️ **Detailed, share-safe logs** — dark log viewer with Copy/Save/Clear; tokens, keys, home paths, and cookies are redacted automatically.

## 📦 Supported sources

| Source | Status | Notes |
| --- | :---: | --- |
| Manual link | ✅ Supported | Direct APK/XAPK/APKS/APKM, store page URLs, extensionless/redirect URLs |
| Morphe link & public resolver | ✅ Supported | `webSearchUrl` and `api.morphe.software` |
| APKMirror | ✅ Supported | Fast same-origin browser page fetches |
| APKPure | ✅ Supported | API/direct + browser page fallback, package-filtered links |
| APKCube | ✅ Supported | Desktop browser flow, auto hold + Turnstile + bundle download |
| Uptodown | ⚠️ API ✅ / browser fallback manual | Mobile API works; web Turnstile fallback requires a manual check |
| Aptoide | ✅ Supported | Public API, exact version codes, MD5 verification |
| Appteka | ✅ Supported | Search/app pages, SHA-1 verification |
| F-Droid | ✅ Supported | Official package API |
| GitHub / GitLab / Gitea releases | ✅ Supported | Release assets; optional GitHub token and pinned repos |

## 🖥️ Included

- 🏠 **Home quick actions:** Install app, Check for updates, Inspect APK, View log, Source status, Desktop shortcut, Open data folder, Back up / Import / Reset settings
- 🔎 **APK inspector:** package, version, versionCode, minSdk, MD5/SHA-1/SHA-256, signer certificate SHA-256, algorithm, validity
- 🛡️ **VirusTotal opt-in:** SHA-256 lookup and optional 32 MB upload, never blocks a download
- 🎨 **Themes:** Dark, AMOLED, Light, System; 13 accent presets and custom colour
- 🌍 **Languages:** System, English, Nederlands, Deutsch, Français, Español
- 🧰 **Installer & updater:** side-by-side JAR install, cross-platform launchers, desktop shortcut, GitHub release check with SHA-256 verification
- ⬇️ **Downloads:** multi-connection HTTP Range downloads, validated cache, browser verification toggle

## 📥 Downloads

| Asset | Description |
| --- | --- |
| `MorpheDownloadHelperDesktop-v0.2.0-package.zip` | JAR + Windows/macOS/Linux launchers + README + CHANGELOG + LICENSE |
| `MorpheDownloadHelperDesktop-v0.2.0.jar` | Standalone helper JAR (Java 17+) |
| `SHA256SUMS.txt` | SHA-256 checksums for both downloads |

**Quick start:** download the package, extract it, and launch the launcher for your platform (`.bat` on Windows, `.command` on macOS, `.sh` on Linux). Open the helper window, click **Register helper**, then trust the helper in Morphe Desktop → **Settings → System → APK download helpers**. See the [README](https://github.com/GeneralZyonix/morphe-download-helper-desktop#-installation) for full instructions.

## ⚠️ Known limitations

- ⚠️ **Uptodown browser fallback:** the API path is verified, but the browser Turnstile fallback requires manual completion and has not been fully verified with a failing-API app.
- ⚠️ **Interactive challenges:** Cloudflare/Turnstile pages may require a manual check in the browser window.
- ⚠️ **APKCube:** depends on APKCube's current page markup and selectors.
- ⚠️ **macOS/Linux live checks:** Windows launchers/shortcuts are live-verified; macOS/Linux launchers are unit-tested but still need live verification.
- ⚠️ **VirusTotal live API:** needs your own free VirusTotal API key; mock end-to-end is verified.
- ⚠️ **Morphe Desktop:** support requires a build including PR #507; this helper is a downloader, not a patcher.

## 🧪 Validation

- ✅ 76 unit tests passing; CI green.
- ✅ Live matrix: F-Droid, GitHub (including pinned repos), Morphe resolver, APKMirror, APKPure, APKCube, Aptoide, Appteka, Uptodown API, manual links, and source-order fallthrough.
- ✅ Real Morphe Desktop PR #507 UI smoke test: Reddit `2026.40.0` delivered (142,168,062-byte XAPK from `d.apkpure.com`), UI showed **Downloaded by Morphe Download Helper Desktop · d.apkpure.com** and enabled **Patch**.
- ✅ Installer live-verified with launchers, registration, and Windows shortcut; updater verified with a mock release and SHA-256 checks.
- ✅ APKPure/direct challenge fallback now fails fast instead of stalling on browser navigation.

See [docs/TEST_REPORT.md](https://github.com/GeneralZyonix/morphe-download-helper-desktop/blob/main/docs/TEST_REPORT.md) and [CHANGELOG.md](https://github.com/GeneralZyonix/morphe-download-helper-desktop/blob/main/CHANGELOG.md) for details.

---

**License:** MIT · **Repository:** [GeneralZyonix/morphe-download-helper-desktop](https://github.com/GeneralZyonix/morphe-download-helper-desktop)
