# Desktop helper validation report

Date: 2026-12-21
Build under test: `MorpheDownloadHelperDesktop-v0.2.0.jar` (plus unit tests).
An earlier `0.1.0` code snapshot produced the original source matrix; the
version bump changed only release metadata and the added optional features
below were validated separately on the same code base.

## Source and source-order matrix

All helper requests were run headlessly with `--morphe-request`, isolated data
folders (`MORPHE_HELPER_DATA_DIR`), cache disabled, and 4 parallel download
connections. Every file was validated for package/version/versionCode/minSdk
before delivery.

| Scenario | Configured enabled order | Result | Evidence |
| --- | --- | --- | --- |
| F-Droid app | `fdroid` | Delivered `org.fdroid.fdroid-2.0.3.apk` (12,774,751 B) from `f-droid.org` | First source tried was F-Droid |
| Termux GitHub first | `github, fdroid` | Delivered `com.termux-0.118.3.apk` (35,106,607 B) from `github.com` | GitHub won before F-Droid |
| Termux F-Droid first | `fdroid, github` | Delivered `com.termux-0.118.3.apk` (113,880,067 B) from `f-droid.org` | F-Droid won before GitHub |
| Source fallback order | `morphe, github` | Morphe resolver failed (unsupported Google fallback), then GitHub delivered Termux 0.118.3 | `Trying source` sequence: Morphe link -> Morphe resolver -> GitHub |
| Full chain order | `apkcube, morphe, apkmirror, apkpure, uptodown, fdroid, github` | APKCube, Morphe, APKMirror and APKPure failed in order; Uptodown delivered F-Droid 2.0.3 from `dw.uptodown.com` before F-Droid/GitHub were reached | `Trying source` sequence matched configured order exactly |
| Morphe resolver link | `morphe` | Morphe resolver returned an APKMirror URL; browser verification delivered Reddit 2026.40.0 `.apkm` (68,691,268 B) from `apkmirror.com` | Headless 403 was handled by browser fallback |
| APKMirror browser flow | `apkmirror` | Delivered Reddit 2026.40.0 `.apkm` (68,691,268 B) | Fast same-origin page fetches + one browser download |
| APKPure | `apkpure` | Delivered Termux APK (47,528,846 B) from `data.winudf.com` in 2.7 s | Direct API path; browser fallback package filter fixed |
| Uptodown | `uptodown` | Delivered Termux APK (47,528,846 B) in 5.1 s; earlier WhatsApp 176,804,268 B verified with SHA-256 | Uptodown mobile API path |
| APKCube | `apkcube` | Search/hold automation works, but Cloudflare Turnstile blocked completion in automated runs | Marked experimental; needs interactive verification help |
| VirusTotal opt-in | `fdroid` + mock VirusTotal server | Delivery succeeded; report parsed (`0 malicious, 1 suspicious of 71 engines`); API key absent from stderr and helper.log | Mock API; live test needs a user API key |
| Cache hit | enabled cache on repeat request | Unit-tested and previously validated live | Cache invalidated/revalidated before reuse |
| Manual link | `manual` (configured F-Droid URL) | Delivered `org.fdroid.fdroid-2.0.3.apk` (12,774,751 B) | Tried as first source; log shows manual link URL |
| Aptoide | `aptoide` | Delivered `com.termux-0.118.0.apk` (3,541,788 B) from `pool.apk.aptoide.com` | Exact version code 118 selected; MD5 matched |
| Appteka | `appteka` | Delivered TermuxLite `com.termux-1.2.6.apk` (1,854,156 B) from `appteka.store` | Search/app-page parse; SHA-1 matched |
| GitHub pinned repos | `github` with pinned `termux/termux-app` | Delivered `com.termux-0.118.3.apk` (35,106,607 B) | Pinned repo listed first before discovery results |
| APK signature/checksum logging | Manual F-Droid, Aptoide, Appteka, GitHub runs | Logs include MD5/SHA-1/SHA-256 and signer/certificate details; F-Droid signer cert SHA-256 `43238d51...c9ccab` | Signature status/algorithm displayed |
| APKPure click-fallback package filter | Unit test + live retest | Promo anchors (`com.apkpure.aegon`) filtered; script includes package guard | `NewSourcesTest` added |

APKMirror optimization measured on the Reddit request: live run dropped from
about 12.7 seconds with six full browser navigations to about 9.2 seconds by
using in-page same-origin fetches for app/version/variant pages and caching the
duplicate version page; only search, key page, and the final download use full
browser navigation.

## Installer, updater and cancellation

- **Installer**: installed the real helper jar into an isolated per-user folder,
  wrote all three platform launchers, updated a registration JSON to the
  installed jar, and created a working Windows `.lnk` pointing at the installed
  `.bat` launcher.
- **Updater**: mock GitHub release test verified release parsing, asset
  selection, streaming download, SHA-256 verification, mismatch rejection and
  missing-checksum rejection. Live GitHub check returned `no published release`
  as expected (no tag/release has been published).
- **Cancel**: simulated Morphe's stop sequence (terminate helper descendants
  including Chrome, then the helper process) during an APKMirror browser run.
  Result: helper exited, 0 Chrome processes remained for the helper profile, no
  output file was delivered, and the request folder contained no leftover files.

## Localization

- Added five interface languages: English, Nederlands, Deutsch, Français, Español,
  plus System (follows OS locale).
- Settings UI, dialogs, source names/descriptions, theme/accent labels, log
  viewer, installer/updater dialogs, and APK details use `Messages` /
  `i18n/messages*.properties`.
- Unit test checks all translation bundles contain the same keys and placeholders.
- Rendered screenshots verified English and Dutch layouts; button widths adapt
  to translated labels.
- General settings has **General** and **Sources** tabs (VirusTotal, language,
  manual links, GitHub token/pinned repos).
- Extra settings adds **Inspect APK...** for metadata, checksums, and signing
  certificate details.
- Version bumped to `0.2.0`; `CHANGELOG.md` prepared for the first release.
  No tag or GitHub release has been published.

## Real Morphe Desktop PR #507 retest

- Rebuilt `MorpheDownloadHelperDesktop-v0.2.0.jar`, registered it, updated the
  trusted helper entry in the local Morphe Desktop PR #507 test config, and
  launched the real `morphe-desktop-2.8.0-all.jar` UI.
- Clicked Reddit 2026.40.0 -> **Get with Morphe Download Helper Desktop**.
  UI showed "Started Morphe Download Helper Desktop v0.2.0", live progress
  from sources in configured order, then completed:
  - Log: validated `com.reddit.frontpage 2026.40.0` versionCode 2640090 from
    `d.apkpure.com` (142,168,062-byte XAPK), checksums logged.
  - Log: browser closed, helper exited 0, `Delivered .../com.reddit.frontpage-2026.40.0.xapk`.
  - Morphe UI: "Downloaded by Morphe Download Helper Desktop · d.apkpure.com",
    parsed `v2026.40.0 build 2640090 minSdk=29`, and enabled **Patchen**.
- During the first attempt, APKCube Turnstile waited indefinitely; the helper
  was then updated to cap the Turnstile wait at 20 seconds and throw cleanly so
  source fallback continues. The retest above used that fix and fully completed.
- Cancel test: clicking Morphe's **Annuleren** during the first APKCube browser
  attempt terminated the helper/browser and returned the UI to the apps screen
  with no delivered file.

## Manual/interactive items still needing user help

1. **APKCube**: the helper now opens the compact mobile window, dismisses consent,
  trusted-clicks Download and holds until the ring is full. The next step is a
  Cloudflare Turnstile widget that stayed on its loading spinner in automated
  runs. A real interactive attempt in the user's browser session is needed.
2. **Uptodown browser fallback**: API path is verified; if the API fails and the
  Turnstile browser page opens, a manual Turnstile check/download interaction
  should be verified by the user.
3. **VirusTotal live API**: mock end-to-end is verified; live report lookup needs
   the user's free VirusTotal API key.
4. **Updater live verification**: needs a published GitHub release (do not tag
   or publish without explicit approval).
