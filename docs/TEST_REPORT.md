# Desktop helper validation report

Date: 2026-12-21
Build under test: `MorpheDownloadHelperDesktop-v0.3.0.jar` (plus 78 unit tests).
The source matrix and real Morphe retest below were performed on the `0.2.0`
build; `0.2.1` restored the original Patch Pass logo, developer credit/community
links, and packaged launcher JVM flags; `0.3.0` adds the **Install or update
app** dialog with **Check for updates…**, fixes tab-bar bottom clipping, and
localizes the new strings (78 unit tests passing; UI screenshots re-rendered
with v0.3.0).
An earlier `0.1.0` code snapshot produced the original source matrix; the
version bump changed release metadata and the added features below were
validated on the same code base.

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
| APKCube | `apkcube` | Fresh browser profile: delivered `com.simplemobiletools.calculator-any.apks` (20,266,902 B) from `apkcube.com` in 14.1 s | Desktop viewport flow: trusted click -> hold ring -> Turnstile token 752 -> bundle-download dialog click -> browser download captured |
| VirusTotal opt-in | `fdroid` + mock VirusTotal server | Delivery succeeded; report parsed (`0 malicious, 1 suspicious of 71 engines`); API key absent from stderr and helper.log | Mock API; live test needs a user API key |
| Cache hit | enabled cache on repeat request | Unit-tested and previously validated live | Cache invalidated/revalidated before reuse |
| Manual link | `manual` (configured F-Droid URL) | Delivered `org.fdroid.fdroid-2.0.3.apk` (12,774,751 B) | Tried as first source; log shows manual link URL |
| Manual redirect link | `manual` (`https://telegram.org/dl/android/apk`) | Downloaded 98,112,194-byte APK in 4.4 s via direct redirect path and validated package; official Telegram link reported `org.telegram.messenger.web` instead of `org.telegram.messenger`, so validation rejected it and the chain continued to APKPure (Telegram 13.4.5, 38,622,250 B) | No `Unsupported link host` or misleading browser error; redirect + package validation work |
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

## APKCube feedback fixes (desktop flow)

The earlier APKCube attempt failed with Cloudflare Turnstile error `600010`
because the browser used mobile emulation; the flow also returned after
verification without handling APKCube's final bundle-download dialog, leaving
the helper waiting 180 seconds for a download.

Changes verified live on `com.simplemobiletools.calculator` (Simple Calculator):

- Removed `setMobileEmulation(true)`; the desktop user agent/viewport no longer
  triggers error `600010`.
- Added pointer approach/movement while holding the verification ring so the
  site's gesture check accepts the hold (without movement the page accepted the
  Turnstile token but the response was rejected with HTTP 403).
- After Turnstile (`token=752`), the helper waits for the **Bundel downloaden**
  dialog and trusted-clicks its final **APKS downloaden** button, which starts
  the browser download captured by `BrowserSession`.
- Verified twice: once with a fresh browser profile (14.1 s total, 20,266,902 B
  APKS, validation passed, delivered from `apkcube.com`) and once with a warm
  profile (19.2 s total, same file). Both runs logged token 752 and no
  Turnstile 600010 error.
- Turnstile widget/error cases fail fast instead of hanging; post-verification
  error text is detected and surfaced.

## UI feedback fixes

- Rebuilt `SettingsWindow` as a modern top-header + top tab bar window
  (**Home / Sources / Downloads / Settings**) with readable high-contrast
  active tabs and a 64px header logo.
- Restored the original **Patch Pass** logo matching the mobile app, using the
  official 1024×1024 artwork cleaned of white corners and pre-rendered at
  128px for the header and in multi-size ICO frames with area-averaged
  downscaling.
- Added the developer credit and community links: Home shows **Developed by
  GeneralZyonix** (clickable), and Settings → **About & links** shows the
  developer avatar plus buttons for Desktop GitHub, Reddit, and Android GitHub.
  Links open in the default browser and localized labels exist in all five UI
  languages; `DeveloperLinksTest` checks the URLs.
- Added crisp rendering hints (LCD subpixel text AA, fractional metrics, pure
  stroke control, bicubic scaling), switched card/tab/chip borders to smooth
  half-pixel-aligned `RoundRectangle2D` shapes, and added matching JVM
  rendering flags to the Windows/macOS/Linux launchers and desktop shortcut
  arguments. `IconAssetTest` asserts transparent corners and multiple ICO
  frames.
- Fixed right-side clipping by replacing fixed-width HTML labels/descriptions
  and fixing BoxLayout alignment; all settings cards, appearance chips, custom
  colour apply row, and installation buttons fit at 1100×760 and at the 940px
  minimum width.
- Made the source list scrollable with a styled scrollbar; all ten sources are
  reachable, including Uptodown and GitHub, with no fixed-height cutoff.
- Merged General and Extra settings into one Settings tab (appearance,
  language, VirusTotal, manual links, GitHub token/pinned repos, installation
  location); removed the separate General settings dialog, Extra settings menu,
  and Save settings button.
- Auto-save on every control change (debounced text edits flush on focus loss,
  window close, and UI rebuild).
- Added install-location picker in Settings → Installation and in the Install
  app dialog; `installDir` is persisted in `settings.json`, honored by
  `AppInstaller`/updater, and covered by `HelperSettingsTest` and
  `UpdateAndInstallTest`.
- Screenshot-rendered verification covered English and Dutch, dark and light
  themes, registered and unregistered states, and 1100×760 / 940×660 sizes.
  Unregistered state keeps only Register helper enabled; registered state hides
  the register button.

## Installer, updater and cancellation

- **Installer**: installed the real helper jar into an isolated per-user folder,
  wrote all three platform launchers, updated a registration JSON to the
  installed jar, and created a working Windows `.lnk` pointing at the installed
  `.bat` launcher. Custom install-folder behavior verified by unit tests.
- **Updater**: mock GitHub release test verified release parsing, asset
  selection, streaming download, SHA-256 verification, mismatch rejection and
  missing-checksum rejection. Live GitHub check returned `no published release`
  as expected (no tag/release has been published).
- **Cancel**: simulated Morphe's stop sequence (terminate helper descendants
  including Chrome, then the helper process) during an APKMirror browser run.
  Result: helper exited, 0 Chrome processes remained for the helper profile, no
  output file was delivered, and the request folder contained no leftover files.

## Localization

- Five interface languages: English, Nederlands, Deutsch, Français, Español,
  plus System (follows OS locale).
- Settings UI, tabs, Home quick actions, Settings cards/dialogs, source names/
  descriptions, theme/accent labels, log viewer, installer/updater dialogs,
  and APK details use `Messages` / `i18n/messages*.properties`.
- Unit test checks all translation bundles contain the same keys and
  placeholders (including the new tab/home/settings/install-location keys).
- Rendered screenshots verified English and Dutch layouts; wrapped labels avoid
  clipping in both languages.
- `0.3.0`: live window inspection verified the tab bar is no longer clipped and
  the **Install or update app** dialog shows the update hint and **Check for
  updates…** button; all 78 unit tests pass with the new localized keys present
  in every bundle.
- Version bumped to `0.3.0` and tagged for the `0.3.0` release on 2026-12-21
  (with `0.2.0` kept as the first public release and `0.2.1` as the
  logo/developer-links release).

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
- Latest-jar smoke retest after the UI/APKCube/APKPure fallback fixes:
  launched Morphe Desktop with a fresh helper data folder, searched Reddit,
  clicked **Get with Morphe Download Helper Desktop**, and completed in 22.0 s.
  Delivered `com.reddit.frontpage-2026.40.0.xapk` (142,168,062 B, versionCode
  2640090, minSdk 29, source `d.apkpure.com`); Morphe UI showed "Downloaded by
  Morphe Download Helper Desktop · d.apkpure.com" and enabled **Patch**.
  The APKPure browser-page fallback was used after a direct challenge and no
  longer stalls in browser navigation.
- During the first attempt, APKCube Turnstile waited indefinitely; the helper
  was then updated to cap the Turnstile wait and throw cleanly so source
  fallback continues. The retest above used that fix and fully completed.
- Cancel test: clicking Morphe's **Annuleren** during the first APKCube browser
  attempt terminated the helper/browser and returned the UI to the apps screen
  with no delivered file.

## Manual/interactive items still needing user help

1. **Uptodown browser fallback**: API path is verified; a test app whose API
   path fails while the web page succeeds was not identified among the common
   apps probed (Instagram, Spotify, Telegram, TikTok, Snapchat, Discord,
   Twitter, Facebook, Netflix, Adobe Reader, Duolingo, Truecaller, Waze,
   Airbnb, Uber, PayPal, eBay, Shazam, SoundCloud, Deezer, Simple Calculator
   and others all succeeded through the mobile API). The web download page was
   verified to contain Turnstile; if the API fails and the browser page opens,
   a manual Turnstile check/download interaction should be verified by the user.
2. **VirusTotal live API**: mock end-to-end is verified; live report lookup needs
   the user's free VirusTotal API key.
3. **Updater live verification**: needs a published GitHub release (do not tag
   or publish without explicit approval).
