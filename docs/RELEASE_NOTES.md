<div align="center">

<img src="https://raw.githubusercontent.com/GeneralZyonix/morphe-download-helper-desktop/main/docs/icon.png" width="110" alt="Morphe Download Helper Desktop icon">

# 🔄 Morphe Download Helper Desktop v0.3.0

**Install or update flow polished • tab clipping fixed**

**Developed by [GeneralZyonix](https://github.com/GeneralZyonix)**

[![Java](https://img.shields.io/badge/Java-17%2B-orange?style=flat-square)](https://adoptium.net/)
[![Platforms](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-4f46e5?style=flat-square)](#-downloads)
[![Morphe Desktop](https://img.shields.io/badge/Morphe%20Desktop-PR%20%23507-0ea5e9?style=flat-square)](https://github.com/MorpheApp/morphe-desktop/pull/507)

</div>

> [!WARNING]
> **Unofficial community project.** Not affiliated with, endorsed by, or maintained by the Morphe project.
> Requires a Morphe Desktop build with external download-helper support (upstream PR [#507](https://github.com/MorpheApp/morphe-desktop/pull/507)).

![Morphe Download Helper Desktop window](https://raw.githubusercontent.com/GeneralZyonix/morphe-download-helper-desktop/main/docs/app-window.png)

## ✨ What's new in v0.3.0

- 🔄 **Install or update app dialog** — the installer dialog is now clearly about both installing and updating, with a **Check for updates…** button right beside **Install**. It opens the GitHub-release updater and verifies downloads with `SHA256SUMS.txt`.
- 💡 **Clearer update guidance** — the dialog explains that updates are installed side by side and picked up by the launchers on the next launch, so you do not need to reinstall manually.
- 🌐 **Localized everywhere** — the new dialog title, update hint, and **Check for updates…** button are translated in English, Nederlands, Deutsch, Français, and Español.
- 🖼️ **Tab clipping fixed** — corrected tab-bar padding and alignment so the bottom border and rounded corners of the Home, Sources, Downloads, and Settings tabs are no longer clipped, including at 1920×1080 and high-DPI scaling.
- ✅ **Carries forward v0.2.1 and v0.2.0** — restored original Patch Pass logo, **Developed by GeneralZyonix** credit, community links in Settings, install-location picker, modern tabbed UI, ten download sources, APK inspection, VirusTotal opt-in, and the Morphe Desktop helper protocol.
- ✅ **Validation** — 78 unit tests passing and CI green.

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
| `MorpheDownloadHelperDesktop-v0.3.0-package.zip` | JAR + Windows/macOS/Linux launchers + README + CHANGELOG + LICENSE |
| `MorpheDownloadHelperDesktop-v0.3.0.jar` | Standalone helper JAR (Java 17+) |
| `SHA256SUMS.txt` | SHA-256 checksums for both downloads |

**Quick start:** download the package, extract it, and launch the launcher for your platform (`.bat` on Windows, `.command` on macOS, `.sh` on Linux). Open the helper window, click **Register helper**, then trust the helper in Morphe Desktop → **Settings → System → APK download helpers**. To update an installed copy, use **Install app** on Home and click **Check for updates…** in the installer dialog. Previous releases: [v0.2.1](https://github.com/GeneralZyonix/morphe-download-helper-desktop/releases/tag/v0.2.1) and [v0.2.0](https://github.com/GeneralZyonix/morphe-download-helper-desktop/releases/tag/v0.2.0).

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
- ✅ Live window verification: installer dialog shows the update hint and working **Check for updates…** button; tab bar bottom border no longer clips.
- ✅ Live matrix from v0.2.0: F-Droid, GitHub (including pinned repos), Morphe resolver, APKMirror, APKPure, APKCube, Aptoide, Appteka, Uptodown API, manual links, and source-order fallthrough.
- ✅ Real Morphe Desktop PR #507 UI smoke test: Reddit `2026.40.0` delivered (142,168,062-byte XAPK from `d.apkpure.com`), UI showed **Downloaded by Morphe Download Helper Desktop · d.apkpure.com** and enabled **Patch**.
- ✅ Installer live-verified with launchers, registration, and Windows shortcut; updater verified with a mock release and SHA-256 checks.

See [docs/TEST_REPORT.md](https://github.com/GeneralZyonix/morphe-download-helper-desktop/blob/main/docs/TEST_REPORT.md) and [CHANGELOG.md](https://github.com/GeneralZyonix/morphe-download-helper-desktop/blob/main/CHANGELOG.md) for details.

---

**License:** MIT · **Repository:** [GeneralZyonix/morphe-download-helper-desktop](https://github.com/GeneralZyonix/morphe-download-helper-desktop)
