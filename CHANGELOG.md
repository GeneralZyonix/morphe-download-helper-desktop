# Changelog

All notable changes to **Morphe Download Helper Desktop** are documented here.
Version `0.2.0` is prepared as the first public release; no tag or release has
been published yet.

## [0.2.0] - Unreleased (prepared first release)

### Added

- **Morphe Desktop helper protocol v1** integration: `--morphe-describe`,
  `--morphe-request`, progress/result JSON, package/version/build/minSdk/ABI
  validation, and atomic file delivery.
- **Download sources**: Manual link, Morphe link & resolver, APKMirror, APKPure,
  APKCube, Aptoide, Appteka, Uptodown, F-Droid, and GitHub/GitLab/Gitea release
  assets, with per-source enable/reorder controls, source health stats, and
  exact source-order execution.
- **Manual links**: user-supplied direct APK/XAPK/APKS/APKM URLs or supported
  page URLs under General settings → Sources.
- **Aptoide source**: public API version lookup (`listAppVersions`/`getApp`),
  exact version codes, MD5 verification, and direct pool downloads.
- **Appteka source**: HTML search/app-page parsing, older-version lookup,
  signed direct download links, and SHA-1 verification.
- **GitHub options**: optional GitHub API token (stored locally, never logged),
  pinned repositories tried before discovery, and broader release-tag matching
  (`v1.2.3`, `release-1.2.3`, `app-v1.2.3-beta`, `-release` suffixes, etc.).
- **APK details inspector** (Extra settings → Inspect APK…): package/version/
  versionCode/minSdk/size, MD5/SHA-1/SHA-256 checksums, APK signature status,
  signer subject, certificate SHA-256, algorithm, and validity dates.
  Validation and delivery logs now also include MD5/SHA-1/SHA-256 and signature
  details.
- **Opt-in VirusTotal checks** under General settings: SHA-256 lookup by
  default, optional upload of unknown files up to the 32 MB public API limit,
  rate-limit/auth reporting, and never blocking delivery.
- **General settings dialog** with General/Sources tabs for VirusTotal, UI
  language, manual links, and GitHub options.
- **Installer and updater**: per-user install with platform launchers and
  registration update; GitHub latest-release check with `SHA256SUMS.txt`
  verification and side-by-side jar installation.
- **Localization**: System, English, Nederlands, Deutsch, Français, and Español
  for the settings UI, dialogs, source descriptions, theme labels, and
  installer/updater flows.
- **Desktop launchers and shortcuts** for Windows, macOS, and Linux, with
  confirmation before creating desktop shortcuts.
- **Detailed sanitized logs**: rolling log viewer with Copy/Save/Clear,
  environment/request/settings snapshots, HTTP/browser steps, cache decisions,
  validation metadata, SHA-256, errors and stack frames; home paths, URL
  tokens/keys/signatures, and Authorization/Cookie values are automatically
  redacted before logging.

### Improved

- **APKMirror browser flow** uses fast same-origin in-page fetches and request
  page caching after the initial browser clearance, reducing full browser
  navigations and live run time.
- **APKCube mobile flow** opens a compact mobile-sized browser window, handles
  the consent banner, trusted-clicks Download, auto-holds until the
  verification ring is full, and falls back to user assistance for Turnstile.
- **APKPure browser fallback** filters direct/click links strictly by the
  requested package so promotional links cannot be downloaded accidentally.
- **Browser diagnostics** log console warnings/errors, JS exceptions, failed
  network requests, navigation guard blocks, and challenge/verification state.
- **APKMirror challenge handling** retries once after clearing stale cookies for
  blocked pages.

### Fixed

- Prevented re-downloading the same rejected APK link.
- Filtered APKPure direct and click-fallback links by package name.
- Skipped futile Uptodown browser retries after validation failures.
- Hardened cancellation behavior and browser cleanup with Morphe process
  termination.
- Fixed APKMirror/APKPure/Uptodown/APKCube browser-session regressions observed
  in real Morphe Desktop runs.

### Validation

- Unit test suite covering settings, localization bundle parity, cache, HTTP
  segmented downloads, APK validation, source parsers, VirusTotal, updater,
  installer, signature/checksum inspection, manual links, and source-order
  behavior.
- Live matrix validated F-Droid, GitHub (including pinned repos), Morphe
  resolver, APKMirror, APKPure, Uptodown, Aptoide, Appteka, manual links, and
  source-order fallthrough. See `docs/TEST_REPORT.md`.
- Installer live-verified in an isolated folder with launchers, registration,
  and Windows shortcut; updater verified with a mock GitHub release and SHA-256
  checks.

### Known limitations

- APKCube's final Cloudflare Turnstile step may require manual interaction in
  the browser window.
- Uptodown's browser Turnstile fallback requires manual completion when the
  API path does not provide the file.
- Live VirusTotal lookups require a user-supplied API key.
- Automatic GitHub discovery requires a version and respects GitHub API rate
  limits unless a token is configured.
- Real macOS/Linux launcher and shortcut verification still needs those
  platforms; Windows was live-verified.
