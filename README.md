# Morphe Download Helper Desktop

**Morphe Download Helper Desktop** is the cross-platform desktop companion to
[Morphe Download Helper](https://github.com/GeneralZyonix/morphe-download-helper).
It finds the original APK Morphe Desktop needs, verifies that it matches the
requested package/version/build, and hands the file back through Morphe
Desktop's external download-helper protocol.

> **Unofficial:** this project is not affiliated with, endorsed by, or maintained
> by the Morphe project. Morphe ships no helper of its own and does not endorse
> any helper.

> **Status: 0.2.0 (first public release prepared; not yet tagged or published).**
> Requires a Morphe Desktop build with download-helper support (upstream PR
> [#507](https://github.com/MorpheApp/morphe-desktop/pull/507)).

![Morphe Download Helper Desktop window](docs/app-window.png)

## Relationship to the Android helper

The desktop helper keeps the same contract and validation rules as the Android
app:

- same request fields as Morphe Manager, including package, app name, version
  name, version codes, device build code, compatible versions, ABIs, form
  factor, and split-archive permission;
- the exact same package/version/build checks before hand-off;
- the same "downloader, not patcher" rule: it never installs, modifies, or
  uploads an app;
- APK, XAPK, APKS, and APKM support when the request allows split archives;
- the same source order ideas (Manual link, Morphe link/resolver, APKMirror,
  APKPure, APKCube, Aptoide, Appteka, Uptodown, F-Droid, GitHub releases), now
  configurable in the desktop settings window.

It is **not** a port of the Android app's UI or Android-only plumbing. Morphe
Desktop starts a helper jar with a `request.json` file, writes progress/result
JSON back to a request folder, and expects one validated file in an output
folder. There are no Android Activities, Intents, WebViews, or
SharedPreferences here. The helper is a self-contained Java 17 jar built with
Gradle and uses OkHttp, org.json, and apk-parser.

## Supported sources (0.2.0)

| Source | Status |
| --- | --- |
| Manual link (configured URLs) | Supported for direct APK/XAPK/APKS/APKM, extensionless/redirect URLs, and supported page links |
| Morphe link (`webSearchUrl` and resolver redirects) | Supported |
| Morphe public resolver API (`api.morphe.software`) | Supported |
| F-Droid package API | Supported |
| APKPure direct endpoint + mobile version API | Supported, with browser page fallback |
| Uptodown mobile API | Supported, with Turnstile browser fallback |
| APKMirror HTML resolver | Supported, with fast browser verification fallback |
| APKCube catalogue | Supported desktop browser flow (auto hold + Turnstile + bundle download) |
| Aptoide public API | Supported (`listAppVersions`/`getApp`, MD5 verification) |
| Appteka store | Supported (HTML search/app pages, older versions, SHA-1 verification) |
| GitHub/GitLab/Gitea release assets | Supported (GitHub token/pinned repos optional; automatic search needs a version) |

Cloudflare-protected source flows (notably APKMirror, APKPure, APKCube, and
Uptodown) use a visible Chrome, Edge, Chromium, or Brave window when plain HTTP
gets a challenge. The helper opens the browser lazily the first time a source
in the configured order actually needs verification, rather than after trying
every later source first. It reuses the browser's page HTML and cookies, and
downloads through the browser session when the CDN rejects a plain HTTP
download. Set `MORPHE_HELPER_BROWSER` to override the browser executable path.
The dedicated browser profile is kept under the helper's per-user data folder
so clearance can persist between requests.

APKCube uses a desktop browser user agent and viewport (mobile emulation was
removed because it triggered Cloudflare Turnstile error `600010`). Its flow
dismisses the consent banner, trusted-clicks **Download**, holds the
verification ring until full (with pointer movement while held), waits for the
Turnstile token, then clicks the final **APKS downloaden** button in the
bundle dialog so the browser download is captured by the helper.

## Settings window, cache, and downloads

Running the jar with no arguments opens a modern tabbed desktop window with
high-DPI fonts and a transparent multi-size app icon. The top tab bar has four
pages:

- **Home** - registration status, active source/cache summary, and quick
  actions: **Install app** (with install-folder picker), **Check for updates**,
  **Inspect APK**, **View log**, **Source status**, **Desktop shortcut**,
  **Open data folder**, **Back up settings**, **Import settings**, and
  **Reset settings**.
- **Sources** - the complete, scrollable source list. Enable/disable and
  reorder sources with the arrow buttons; checked sources are tried from top
  to bottom.
- **Downloads** - multi-connection downloads (large files 5 MB+ that support
  HTTP Range are fetched over 2-8 parallel connections, default 4; otherwise a
  single resumable stream), browser verification on/off, and local cache
  controls (enable/disable, clear, keep-for days, maximum size).
- **Settings** - one unified, auto-saving settings page combining everything
  that used to be split between General and Extra settings:
  - **Appearance**: Dark, AMOLED, Light, System modes; all accent presets
    (Original, Aurora, Mint, Forest, Gold, Sunset, Rose, Berry, Ice, Ocean,
    Mono, Material You); custom base colour (`#RRGGBB`); "Tint backgrounds from
    accent". Changes apply immediately.
  - **Language**: System, English, Nederlands, Deutsch, Français, Español.
  - **VirusTotal (opt-in)**: checks the delivered file's SHA-256 hash after
    download; only the hash is sent by default. Optional upload of unknown
    files is limited to the public API size limit (32 MB). VirusTotal problems
    never fail a download, and the API key is stored only in `settings.json`
    and is never logged.
  - **Manual links**: one URL per line, tried by the Manual link source.
    Direct APK/XAPK/APKS/APKM and extensionless/redirecting URLs (for example
    `https://telegram.org/dl/android/apk`) are downloaded directly; supported
    store page URLs are resolved normally.
  - **GitHub**: optional API token (stored locally, never logged) and pinned
    repositories (one `owner/repo` per line, searched before discovery).
  - **Installation**: shows the current install folder with **Change
    location…** and **Use default** buttons. The chosen folder is stored in
    `settings.json` as `installDir` and used by the installer and updater.

There is no **Save settings** button: every toggle, chip, stepper, folder
choice, and text edit saves automatically to `settings.json` under the
helper's per-user data folder. The footer shows the auto-save status.

**On first launch the settings stay locked and only the Register helper button
is enabled**; clicking it writes the helper's registration JSON so Morphe
Desktop can find it. Once registered, the button is hidden and the header
shows a registered badge.

Other details:

- **Local cache** - validated APKs are cached by exact package/version/build/
  ABI request, revalidated before reuse, and pruned by the configured cache
  limits.
- **Source status** - per-source attempt/success/failure counts, last
  duration, last error, and a Reset stats button.
- **Inspect APK** - choose an APK or split archive to inspect package/version/
  versionCode/minSdk metadata, MD5/SHA-1/SHA-256 checksums, signature status,
  signer certificate SHA-256, signature algorithm, and certificate validity
  dates. Validation/delivery logs also include checksums and signature details.
- **View log** - detailed rolling helper log viewer with **Copy**, **Save…**,
  and **Clear** (also written to `logs/helper.log` under the data folder). It
  summarizes what is recorded and shows a privacy notice. Each request logs
  the helper/Java/OS environment, complete request fields, settings snapshot,
  source order and attempts with durations, HTTP statuses/content types/timings,
  browser steps/challenge state/download events, cache decisions, validation
  metadata (package/version/versionCode/minSdk/size), MD5/SHA-1/SHA-256 and
  signature details. User home paths, URL tokens/keys/signatures, and
  Authorization/Cookie values are redacted automatically before the log is
  written, so copied/saved logs are safer to share with issue reports.
- **Desktop shortcut** - asks for confirmation first, then creates a clickable
  launcher on the current user's Desktop (`.lnk` on Windows, `.command` on
  macOS, `.desktop` entry on Linux). It uses the high-resolution transparent
  icon.
- **Install app** - installs the helper jar and platform launchers into the
  chosen folder (or the per-user default), updates the Morphe registration to
  point at the installed copy, and optionally creates a desktop shortcut.
  Installed updates are placed side by side and picked up by the launchers on
  the next launch.
- **Check for updates** - checks the public GitHub releases feed, compares
  versions, downloads the release jar, verifies its SHA-256 against
  `SHA256SUMS.txt`, and installs it into the configured install folder. No
  release is published automatically.
- **APKMirror browser optimization** - after the first browser clearance page,
  same-origin app/version/variant pages are fetched with in-page browser fetch
  and cached within the request, reducing full browser navigations.
- **Uptodown** - API path first; if it fails, the visible browser opens the
  Uptodown download page so the user can complete the Turnstile check and click
  Download.

Limitations in this milestone:

- Sites that require an interactive Cloudflare/Turnstile check open a browser
  window; the user may need to complete the check there.
- APKCube's flow depends on APKCube's current page markup; if the site changes
  its dialogs or selectors, the flow may need updating.
- GitHub automatic search requires a version and is subject to GitHub API rate
  limits unless a token is configured under **Settings**.
- Updating installs a new side-by-side jar; restart the helper to use it. The
  SIGTERM/cancel path exits cleanly and Morphe stops the helper and browser
  descendants.

## Build

Requires JDK 17 or 21 (the included Gradle 8.9 wrapper is tested with JDK 21).

```bash
./gradlew test
./gradlew fatJar
```

The runnable jar is written to:

```text
build/libs/MorpheDownloadHelperDesktop-v0.2.0.jar
```

## Easy launch

Put the launcher next to the jar in the same folder:

- **Windows:** double-click `Start-Morphe-Download-Helper.bat`. It finds the
  newest `MorpheDownloadHelperDesktop*.jar` beside it and starts it with
  `javaw`/`java`, so `.jar` file associations are not needed.
- **macOS:** double-click `Start-Morphe-Download-Helper.command` (if macOS
  blocks it, right-click -> Open, or run `chmod +x` on it once).
- **Linux:** run `./start-morphe-download-helper.sh` (or `sh
  start-morphe-download-helper.sh`).

The launchers need Java 17 or newer installed. If Java is missing they show a
short message pointing to https://adoptium.net/.

## Register with Morphe Desktop

Run the jar once with no arguments, or double-click the launcher for your
platform, to open the settings window:

```bash
java -jar build/libs/MorpheDownloadHelperDesktop-v0.2.0.jar
```

Settings are locked until the helper is registered. Click the accent-colored
**Register helper** button on the Home tab; no terminal command is required.

For scripts or headless setups, `--register` does the same registration without
opening the window. It writes `be.alterra.morphehelper.desktop.json` to
Morphe's per-user helper folder:

- Windows: `%APPDATA%\Morphe\download-helpers\`
- macOS: `~/Library/Application Support/Morphe/download-helpers/`
- Linux: `$XDG_CONFIG_HOME/morphe/download-helpers/` (or
  `~/.config/morphe/download-helpers/`)

Then open Morphe Desktop -> **Settings -> System -> APK download helpers**,
click **Rescan** if needed, and **Trust** the helper. You can also use **Add
helper...** and pick the jar; Morphe runs it with `--morphe-describe`.

## How Morphe runs the helper

Morphe creates a request folder containing `request.json` and an empty
`output/` folder, then runs:

```text
java -jar MorpheDownloadHelperDesktop-v0.2.0.jar --morphe-request <request.json>
```

The helper writes `progress.json` next to `request.json` while working and
puts exactly one validated `.apk`, `.apkm`, `.apks`, or `.xapk` file into the
request's `output/` folder. Exit codes: `0` = file delivered, `1` = failure,
`2` = cancelled (not currently used; Morphe cancels by stopping the process).

Optional `result.json` carries the failure message shown by Morphe and the
host name of the source that supplied the file.

## Tests

```bash
./gradlew test
```

The unit tests cover request parsing (including compatible-version fallback),
registration/`--morphe-describe` JSON, APK/XAPK validation and minSdk checks
with a tiny fixture built by `aapt2`, atomic progress/result writes,
settings/cache/theme round-trips, install-folder persistence, cache and
source-health logging, segmented HTTP Range downloads,
GitHub/APKPure/APKCube/Aptoide/Appteka/manual-link parsing, localization bundle
parity, icon transparency/multi-size ICO assets, VirusTotal, updater/installer,
signature/checksum inspection, manual redirect downloads, and desktop shortcut
creation.

CI runs the tests and builds the jar on every push/PR
(`.github/workflows/build.yml`). Pushing a `v*` tag triggers
`.github/workflows/release.yml`, which verifies the tag matches the Gradle
version, builds the jar, packages it with the launchers and README, and writes
`SHA256SUMS.txt`. See [docs/ANDROID_SYNC.md](docs/ANDROID_SYNC.md) for keeping
shared parsers in sync with the Android helper,
[docs/TEST_REPORT.md](docs/TEST_REPORT.md) for the latest source/app validation
matrix, and [CHANGELOG.md](CHANGELOG.md) for release notes.

## License

MIT - see [LICENSE](LICENSE).
