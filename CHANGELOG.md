# Changelog

All notable changes to **Morphe Download Helper Desktop** are documented here.
Version `0.3.0` is the latest public release; `0.2.0` was the first public
release and `0.2.1` restored the original Patch Pass logo and added developer
links.

## [0.3.0] - 2026-12-21

### Added

- **Update shortcut in the installer dialog** - The **Install or update app**
  dialog now includes a **Check for updates…** button that opens the
  GitHub-release updater directly, plus an update hint explaining that new
  versions are verified with SHA-256, installed side by side, and picked up by
  the launchers on the next launch.

### Changed

- Renamed the installer dialog to **Install or update app** and localized the
  new update button and hint in English, Nederlands, Deutsch, Français, and
  Español.

### Fixed

- Corrected the tab-bar padding and alignment so the bottom border of the tabs
  is no longer clipped, including at 1920×1080 and high-DPI scaling.

## [0.2.1] - 2026-12-21

### Added

- **Developer credit & community links** - Home now shows **Developed by
  GeneralZyonix** (clickable to GitHub), and Settings has an **About & links**
  card with the developer avatar from the mobile app, developer role, and
  buttons opening the desktop GitHub, Reddit post, and Android GitHub repository.

### Changed

- **Restored the original Patch Pass logo** used by the mobile app, rendered from
  the official 1024×1024 artwork with cleaned transparent corners. Generates
  `icon.png` (1024×1024), `header-icon.png` (128×128, pre-rendered for crisp
  display), and multi-size transparent `icon.ico` frames with high-quality
  area-averaged downscaling.
- Updated README and docs with the **Developed by GeneralZyonix** credit and
  community links.

### Fixed

- Packaged Windows/macOS/Linux launchers now pass the same crisp text/UI-scaling
  JVM flags used by the installer-generated launchers.

## [0.2.0] - 2026-12-21

### Added

- **Morphe Desktop helper protocol v1** integration: `--morphe-describe`,
  `--morphe-request`, progress/result JSON, package/version/build/minSdk/ABI
  validation, and atomic file delivery.
- **Download sources**: Manual link, Morphe link & resolver, APKMirror, APKPure,
  APKCube, Aptoide, Appteka, Uptodown, F-Droid, and GitHub/GitLab/Gitea release
  assets, with per-source enable/reorder controls, source health stats, and
  exact source-order execution.
- **Modern tabbed settings window** with **Home**, **Sources**, **Downloads**,
  and **Settings** pages, readable active tabs, high-DPI fonts, a clean
  vector-style transparent logo in PNG/ICO/header sizes, and responsive wrapped
  text that no longer clips on the right.
- **Crisp rendering improvements**: LCD subpixel font antialiasing, fractional
  font metrics, pure stroke control, half-pixel inset card/tab/chip borders, and
  launcher JVM rendering flags for sharper text and smoother rounded corners.
- **Unified Settings tab** merging the old General and Extra settings into one
  auto-saving page: appearance/themes, language, VirusTotal, manual links,
  GitHub token/pinned repos, and installation folder.
- **Auto-save everywhere**: every toggle, chip, stepper, folder choice, and
  text edit saves automatically to `settings.json`; the Save settings button
  and the separate General/Extra dialogs and menus were removed.
- **Install folder picker**: Settings → Installation and the Install app dialog
  let you choose a custom install location or restore the per-user default.
  The chosen `installDir` is persisted in `settings.json` and used by both the
  installer and the updater.
- **Installer and updater**: per-user or custom-folder install with platform
  launchers and registration update; GitHub latest-release check with
  `SHA256SUMS.txt` verification and side-by-side jar installation.
- **Manual links**: user-supplied direct APK/XAPK/APKS/APKM URLs, supported
  page URLs, and extensionless/redirecting URLs (for example
  `https://telegram.org/dl/android/apk`) tried by the Manual link source.
- **Aptoide source**: public API version lookup (`listAppVersions`/`getApp`),
  exact version codes, MD5 verification, and direct pool downloads.
- **Appteka source**: HTML search/app-page parsing, older-version lookup,
  signed direct download links, and SHA-1 verification.
- **GitHub options**: optional GitHub API token (stored locally, never logged),
  pinned repositories tried before discovery, and broader release-tag matching
  (`v1.2.3`, `release-1.2.3`, `app-v1.2.3-beta`, `-release` suffixes, etc.).
- **APK details inspector**: package/version/versionCode/minSdk/size,
  MD5/SHA-1/SHA-256 checksums, APK signature status, signer subject,
  certificate SHA-256, algorithm, and validity dates. Validation and delivery
  logs now also include MD5/SHA-1/SHA-256 and signature details.
- **Opt-in VirusTotal checks**: SHA-256 lookup by default, optional upload of
  unknown files up to the 32 MB public API limit, rate-limit/auth reporting,
  and never blocking delivery.
- **Localization**: System, English, Nederlands, Deutsch, Français, and Español
  for the settings UI, tabs, dialogs, source descriptions, theme labels, and
  installer/updater flows.
- **Desktop launchers and shortcuts** for Windows, macOS, and Linux, with
  confirmation before creating desktop shortcuts and a transparent multi-size
  `icon.ico` for shortcuts/taskbar icons.
- **Detailed sanitized logs**: rolling log viewer with Copy/Save/Clear,
  environment/request/settings snapshots, HTTP/browser steps, cache decisions,
  validation metadata, SHA-256, errors and stack frames; home paths, URL
  tokens/keys/signatures, and Authorization/Cookie values are automatically
  redacted before logging.

### Improved

- **Lazy inline browser verification**: Chrome/Edge now opens as soon as the
  current source needs Cloudflare verification instead of waiting until every
  later source was tried; browser fallback is skipped when there are no
  browser candidates.
- **APKCube desktop flow**: removed mobile emulation that triggered Cloudflare
  Turnstile error `600010`; the desktop viewport flow now dismisses consent,
  trusted-clicks Download, holds the verification ring with pointer movement
  while held, waits for Turnstile, and clicks the final bundle-download button.
  Live-verified with a fresh browser profile in about 14 seconds.
- **APKMirror browser flow** uses fast same-origin in-page fetches and request
  page caching after the initial browser clearance, reducing full browser
  navigations and live run time.
- **APKPure browser fallback** filters direct/click links strictly by the
  requested package so promotional links cannot be downloaded accidentally.
- **Scrollable source list** with a styled scrollbar and no fixed-height cutoff;
  all ten sources remain reachable, and the Uptodown entry is no longer clipped
  by a fixed card height.
- **Responsive settings layout** wraps long descriptions and paths at the
  viewport width instead of using fixed-width HTML labels, eliminating right
  side clipping at the default 1100px window and the 940px minimum width.
- **Browser diagnostics** log console warnings/errors, JS exceptions, failed
  network requests, navigation guard blocks, and challenge/verification state.
- **APKMirror challenge handling** retries once after clearing stale cookies for
  blocked pages.

### Fixed

- **Manual Telegram-style links** on unsupported hosts are now downloaded
  directly (following redirects and validating the result) instead of failing
  with `Unsupported link host` and a misleading browser-verification error.
- **APKCube** no longer fails with Turnstile error `600010`, and no longer waits
  180 seconds after verification because the final bundle-download dialog is
  now handled; Turnstile/widget errors fail fast with clear messages.
- **Source fallback errors**: browser retries now trigger only for challenge/
  browser errors rather than every failure (for example 404 or validation
  mismatches).
- **Source fallback without browser candidates** no longer launches Chrome or
  reports a misleading browser verification error.
- **APKPure direct endpoint challenges** no longer stall for 120 seconds in a
  browser navigation to an HTML page; the direct endpoint fails fast and uses
  APKPure's page/browser fallback, and browser downloads now fail fast when a
  download never starts.
- Prevented re-downloading the same rejected APK link.
- Filtered APKPure direct and click-fallback links by package name.
- Skipped futile Uptodown browser retries after validation failures.
- Hardened cancellation behavior and browser cleanup with Morphe process
  termination.
- Fixed APKMirror/APKPure/Uptodown/APKCube browser-session regressions observed
  in real Morphe Desktop runs.

### Validation

- 76 unit tests covering settings and install-folder persistence, localization
  bundle parity, icon transparency/ICO frames, cache, HTTP segmented downloads,
  APK validation, source parsers, VirusTotal, updater, installer, signature/
  checksum inspection, manual links (including extensionless redirects), and
  source-order behavior.
- Live matrix validated F-Droid, GitHub (including pinned repos), Morphe
  resolver, APKMirror, APKPure, APKCube (fresh profile), Uptodown, Aptoide,
  Appteka, manual links, and source-order fallthrough. See
  `docs/TEST_REPORT.md`.
- Installer live-verified in an isolated folder with launchers, registration,
  and Windows shortcut; updater verified with a mock GitHub release and SHA-256
  checks.
- UI screenshots verified in English and Dutch, dark/light themes, registered/
  unregistered states, 1100×760, and the 940×660 minimum window size.

### Known limitations

- Uptodown's browser Turnstile fallback requires manual completion when the
  API path does not provide the file; the API path remains the fast default.
- Live VirusTotal lookups require a user-supplied API key.
- Automatic GitHub discovery requires a version and respects GitHub API rate
  limits unless a token is configured.
- Real macOS/Linux launcher and shortcut verification still needs those
  platforms; Windows was live-verified.
