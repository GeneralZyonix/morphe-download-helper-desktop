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

![Morphe Download Helper Desktop settings window](docs/app-window.png)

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
| Manual link (configured URLs) | Supported for direct APK/XAPK/APKS/APKM and supported page links |
| Morphe link (`webSearchUrl` and resolver redirects) | Supported |
| Morphe public resolver API (`api.morphe.software`) | Supported |
| F-Droid package API | Supported |
| APKPure direct endpoint + mobile version API | Supported, with browser page fallback |
| Uptodown mobile API | Supported, with Turnstile browser fallback |
| APKMirror HTML resolver | Supported, with fast browser verification fallback |
| APKCube catalogue | Experimental browser flow (auto hold; Turnstile may need a manual check) |
| Aptoide public API | Supported (`listAppVersions`/`getApp`, MD5 verification) |
| Appteka store | Supported (HTML search/app pages, older versions, SHA-1 verification) |
| GitHub/GitLab/Gitea release assets | Supported (GitHub token/pinned repos optional; automatic search needs a version) |

Cloudflare-protected page requests (notably APKMirror) use a visible Chrome,
Edge, Chromium, or Brave window when plain HTTP gets a challenge. The helper
reuses the browser's page HTML and cookies, and downloads through the browser
session when the CDN rejects a plain HTTP download. The helper's headless
sources are tried first, so the browser only opens if they all fail. Set
`MORPHE_HELPER_BROWSER` to override the browser executable path. The dedicated
browser profile is kept under the helper's per-user data folder so clearance
can persist between requests.

## Settings, cache, and downloads

Running the jar with no arguments opens the settings window (dark/light desktop
UI with source order, appearance/themes, toggles, cache stats, registration,
and desktop-shortcut controls). **On first launch the settings stay locked and
only the green Register helper button is enabled**; clicking it writes the
helper's registration JSON so Morphe Desktop can find it. Settings are stored
in `settings.json` under the helper's per-user data folder:

- **Extra settings → Appearance…** — opens a separate themed Appearance dialog with
  mode (Dark, AMOLED, Light, System), all accent presets from the Android
  helper (Original, Aurora, Mint, Forest, Gold, Sunset, Rose, Berry, Ice,
  Ocean, Mono, Material You), a custom base colour scheme (`#RRGGBB`), and the
  "Tint backgrounds from accent" toggle. Changes apply immediately; there is
  also a Reset to defaults button.
- **Source order** — enable/disable and reorder sources; checked sources are
  tried from top to bottom.
- **Multi-connection downloads** — large files (5 MB+) that support HTTP Range
  are fetched over parallel connections (2–8, default 4), otherwise the helper
  falls back to a single resumable stream.
- **Browser verification** — controls whether Chrome/Edge may open for
  Cloudflare challenges.
- **Extra settings -> General settings...** is also available from the main
  action bar; **General settings** has two tabs:
  - **General** - **Language** (System, English, Nederlands, Deutsch, Français,
    Español; System follows the OS language) and the opt-in **VirusTotal
    checks** setting. VirusTotal is off by default; when enabled with a free
    API key, the helper looks up the delivered file's SHA-256 hash after
    download and logs the result. Only the hash is sent unless **Upload unknown
    files for scanning** is also enabled (public API limit 32 MB). VirusTotal
    errors never block or fail a download, and the API key is stored only in
    `settings.json` and is never logged.
  - **Sources** - **Manual links** (one URL per line, tried by the Manual link
    source), optional **GitHub API token** (stored locally, never logged), and
    **pinned GitHub repositories** (one `owner/repo` per line, searched before
    normal GitHub discovery results).
- **Local cache** - validated APKs are cached by exact package/version/build/
  ABI request, revalidated before reuse, and pruned by the configurable **Keep
  for** (days) and **Maximum size** cache limits.
- **Extra settings → Source status…** — per-source attempt/success/failure
  counts, last duration, last error, and a Reset stats button.
- **Extra settings -> Inspect APK...** - choose an APK or split archive to
  inspect package/version/versionCode/minSdk metadata, MD5/SHA-1/SHA-256
  checksums, signature status, signer certificate SHA-256, signature algorithm,
  and certificate validity dates. Validation/delivery logs also include
  checksums and signature details.
- **Extra settings → View log…** — detailed rolling helper log viewer with
  **Copy**, **Save...**, and **Clear** (also written to `logs/helper.log` under
  the data folder). The dialog itself summarizes what is recorded and shows a
  privacy notice; Copy and Save report that they are copying/saving the
  sanitized log. Each request logs the helper/Java/OS environment, complete
  request fields, settings snapshot, source order and attempts with durations,
  HTTP statuses/content types/timings, browser steps/challenge state/download
  events, cache decisions, validation metadata (package/version/versionCode/
  minSdk/size), MD5/SHA-1/SHA-256 and signature details. User home paths, URL
  keys/tokens/signatures, and Authorization/Cookie values are redacted automatically before
  the log is written, so copied/saved logs are safer to share with issue
  reports.
- **Extra settings → Back up settings… / Import settings… / Reset settings…** —
  JSON settings backup, restore with confirmation, and full settings reset.
- **Extra settings → Create desktop shortcut…** — asks for confirmation first, then
  creates a clickable launcher on the current user's Desktop (`.lnk` on
  Windows, `.command` on macOS, `.desktop` entry on Linux). It is available
  once the helper is registered. **Extra settings** also contains **Open data folder**.
  The main action bar only keeps **Save settings**, **General settings**,
  **Register helper**, and **Extra settings**.
- **Extra settings → Install app…** - installs the helper jar and platform
  launchers into a per-user application folder, updates the Morphe registration
  to point at the installed copy, and optionally creates a desktop shortcut.
  Installed updates are placed side by side and picked up by the launchers on
  the next launch.
- **Extra settings → Check for updates…** - checks the public GitHub releases
  feed, compares versions, downloads the release jar, verifies its SHA-256
  against `SHA256SUMS.txt`, and installs it into the per-user application
  folder. No release is published automatically.
- **Localization** - the settings UI supports System, English, Nederlands,
  Deutsch, Français, and Español. Choose the language under **General settings**.
- **APKMirror browser optimization** - after the first browser clearance page,
  same-origin app/version/variant pages are fetched with in-page browser fetch
  and cached within the request, reducing full browser navigations.
- **APKCube mobile flow** - the browser switches to a compact phone-sized window,
  dismisses the consent banner, trusted-clicks Download, and holds the
  verification button until the ring is full; if Cloudflare Turnstile appears
  it waits for the user to complete the check in the window.

Extra settings also handles the Uptodown Turnstile page: Uptodown's API is
tried first, then the visible browser opens its download page so the user can
complete the check and click Download. APKPure uses its API/direct endpoints
first and falls back to its version page in the browser.

Limitations in this milestone:

- Sites that require an interactive Cloudflare/Turnstile check open a browser
  window; the user may need to complete the check there.
- APKCube's final download step auto-clicks and holds verification, but its
  Cloudflare Turnstile step may need a manual check in the browser window and
  the flow can fail on layout changes.
- GitHub automatic search requires a version and is subject to GitHub API rate
  limits unless a token is configured under **General settings → Sources**.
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
  blocks it, right-click → Open, or run `chmod +x` on it once).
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

Settings are locked until the helper is registered. Click the green
**Register helper** button in the app; no terminal command is required.

For scripts or headless setups, `--register` does the same registration without
opening the window. It writes `be.alterra.morphehelper.desktop.json` to
Morphe's per-user helper folder:

- Windows: `%APPDATA%\Morphe\download-helpers\`
- macOS: `~/Library/Application Support/Morphe/download-helpers/`
- Linux: `$XDG_CONFIG_HOME/morphe/download-helpers/` (or
  `~/.config/morphe/download-helpers/`)

Then open Morphe Desktop → **Settings → System → APK download helpers**, click
**Rescan** if needed, and **Trust** the helper. You can also use **Add helper…**
and pick the jar; Morphe runs it with `--morphe-describe`.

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
settings/cache/theme round-trips, cache and source-health logging, segmented
HTTP Range downloads, GitHub/APKPure/APKCube/Aptoide/Appteka/manual-link
parsing, localization bundle parity, VirusTotal, updater/installer,
signature/checksum inspection, and desktop shortcut creation.

CI runs the tests and builds the jar on every push/PR
(`.github/workflows/build.yml`). Pushing a `v*` tag triggers
`.github/workflows/release.yml`, which verifies the tag matches the Gradle
version, builds the jar, packages it with the launchers and README, and writes
`SHA256SUMS.txt`. See [docs/ANDROID_SYNC.md](docs/ANDROID_SYNC.md) for keeping
shared parsers in sync with the Android helper, and
[docs/TEST_REPORT.md](docs/TEST_REPORT.md) for the latest source/app validation
matrix, and [CHANGELOG.md](CHANGELOG.md) for release notes.

## License

MIT — see [LICENSE](LICENSE).
