<div align="center">

<img src="https://raw.githubusercontent.com/GeneralZyonix/morphe-download-helper-desktop/main/docs/icon.png" width="110" alt="Morphe Download Helper Desktop icon">

# 🚀 Morphe Download Helper Desktop v0.2.1

**Restored Patch Pass logo • developer credit • community links**

**Developed by [GeneralZyonix](https://github.com/GeneralZyonix)**

[![Java](https://img.shields.io/badge/Java-17%2B-orange?style=flat-square)](https://adoptium.net/)
[![Platforms](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-4f46e5?style=flat-square)](#-downloads)
[![Morphe Desktop](https://img.shields.io/badge/Morphe%20Desktop-PR%20%23507-0ea5e9?style=flat-square)](https://github.com/MorpheApp/morphe-desktop/pull/507)

</div>

> [!WARNING]
> **Unofficial community project.** Not affiliated with, endorsed by, or maintained by the Morphe project.
> Requires a Morphe Desktop build with external download-helper support (upstream PR [#507](https://github.com/MorpheApp/morphe-desktop/pull/507)).

![Morphe Download Helper Desktop window](https://raw.githubusercontent.com/GeneralZyonix/morphe-download-helper-desktop/main/docs/app-window.png)

## ✨ What's new in v0.2.1

- 🖼️ **Original Patch Pass logo restored, matching the mobile app** — rebuilt from the official 1024×1024 artwork with cleaned transparent corners, a 128×128 pre-rendered header logo, and multi-size transparent `icon.ico` frames using high-quality area-averaged downscaling. Header, window, taskbar, desktop shortcut, and docs now use the same logo as Android.
- 👤 **Developer credit** — Home now shows clickable **Developed by GeneralZyonix**, and **Settings → About & links** shows the GeneralZyonix avatar from the mobile app, the role **Developer of Morphe Download Helper**, and community links.
- 🔗 **Community links in the app** — buttons for **Desktop GitHub**, **Reddit**, and **Android GitHub**, localized in English, Nederlands, Deutsch, Français, and Español.
- ⚙️ **Crisper packaged launchers** — the Windows, macOS, and Linux launchers in the release package now pass the same LCD text/UI-scaling JVM flags used by installer-generated launchers.
- ✅ **Validation** — 78 unit tests passing and CI green; all core protocol/source validation from v0.2.0 carries forward.

## 🔗 Community & links

| Link | Description |
| --- | --- |
| 👤 [GeneralZyonix on GitHub](https://github.com/GeneralZyonix) | Developer profile |
| 💻 [Desktop GitHub](https://github.com/GeneralZyonix/morphe-download-helper-desktop) | This desktop helper's source, issues, and releases |
| 🤖 [Android GitHub](https://github.com/GeneralZyonix/morphe-download-helper) | The companion Android helper |
| 💬 [Reddit post](https://www.reddit.com/r/MorpheApp/comments/1xjmnf3/i_made_an_helper_that_fetches_the_right_apk_for/) | Announcement and community discussion on r/MorpheApp |

## 📦 Downloads

| Asset | Description |
| --- | --- |
| `MorpheDownloadHelperDesktop-v0.2.1-package.zip` | JAR + Windows/macOS/Linux launchers + README + CHANGELOG + LICENSE |
| `MorpheDownloadHelperDesktop-v0.2.1.jar` | Standalone helper JAR (Java 17+) |
| `SHA256SUMS.txt` | SHA-256 checksums for both downloads |

**Quick start:** download the package, extract it, and launch the launcher for your platform (`.bat` on Windows, `.command` on macOS, `.sh` on Linux). Open the helper window, click **Register helper**, then trust the helper in Morphe Desktop → **Settings → System → APK download helpers**. Need the previous first release? It remains available at [v0.2.0](https://github.com/GeneralZyonix/morphe-download-helper-desktop/releases/tag/v0.2.0).

## 🖥️ Supported sources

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

## ⚠️ Known limitations

- ⚠️ **Uptodown browser fallback:** the API path is verified, but the browser Turnstile fallback requires manual completion and has not been fully verified with a failing-API app.
- ⚠️ **Interactive challenges:** Cloudflare/Turnstile pages may require a manual check in the browser window.
- ⚠️ **APKCube:** depends on APKCube's current page markup and selectors.
- ⚠️ **macOS/Linux live checks:** Windows launchers/shortcuts are live-verified; macOS/Linux launchers are unit-tested but still need live verification.
- ⚠️ **VirusTotal live API:** needs your own free VirusTotal API key; mock end-to-end is verified.
- ⚠️ **Morphe Desktop:** support requires a build including PR #507; this helper is a downloader, not a patcher.

## 🧪 Validation

- ✅ 78 unit tests passing; CI green.
- ✅ Live matrix from v0.2.0: F-Droid, GitHub (including pinned repos), Morphe resolver, APKMirror, APKPure, APKCube, Aptoide, Appteka, Uptodown API, manual links, and source-order fallthrough.
- ✅ Real Morphe Desktop PR #507 UI smoke test: Reddit `2026.40.0` delivered (142,168,062-byte XAPK from `d.apkpure.com`), UI showed **Downloaded by Morphe Download Helper Desktop · d.apkpure.com** and enabled **Patch**.
- ✅ Installer live-verified with launchers, registration, and Windows shortcut; updater verified with a mock release and SHA-256 checks.

See [docs/TEST_REPORT.md](https://github.com/GeneralZyonix/morphe-download-helper-desktop/blob/main/docs/TEST_REPORT.md) and [CHANGELOG.md](https://github.com/GeneralZyonix/morphe-download-helper-desktop/blob/main/CHANGELOG.md) for details.

---

**License:** MIT · **Repository:** [GeneralZyonix/morphe-download-helper-desktop](https://github.com/GeneralZyonix/morphe-download-helper-desktop)
