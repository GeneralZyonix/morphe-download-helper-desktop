# Desktop helper validation report

Date: 2026-12-21
Build under test: `MorpheDownloadHelperDesktop-v0.1.0.jar` (plus unit tests)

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
  viewer and installer/updater dialogs use `Messages` / `i18n/messages*.properties`.
- Unit test checks all translation bundles contain the same keys and placeholders.
- Rendered screenshots verified English and Dutch layouts; button widths adapt
  to translated labels.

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
