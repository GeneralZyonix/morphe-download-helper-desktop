# Keeping desktop parsers in sync with the Android helper

The desktop helper is a standalone JVM project, but several pure Java parser
and resolver classes originate in the Android repository
(`GeneralZyonix/morphe-download-helper`). When a change fixes a site parser in
Android, port the same change here and run `./gradlew test`.

| Desktop file | Android source | Local differences |
| --- | --- | --- |
| `ApkMirrorSearch.java` | `app/src/main/java/be/alterra/morphehelper/ApkMirrorSearch.java` | Package name only |
| `ApkPureAssets.java` | `app/.../ApkPureAssets.java` | Package name only |
| `SplitSearchPlan.java` | `app/.../SplitSearchPlan.java` | Package name only |
| `ReleaseRepo.java` | `app/.../ReleaseRepo.java` | Package name only |
| `GitHubReleaseResolver.java` | `app/.../GitHubReleaseResolver.java` | No `android.text.TextUtils`, stderr/file logging, desktop user agent; desktop adds GitHub token/pinned-repo options and broader release-tag matching |
| `AptoideResolver.java` | Desktop-only | Aptoide public API version lookup and MD5 verification |
| `ApptekaResolver.java` | Desktop-only | Appteka HTML search/app-page parsing and SHA-1 verification |
| `ApkSignatureInspector.java` | Desktop-only | APK signature/certificate details via apk-parser |
| `Checksums.java` | Desktop-only | MD5/SHA-1/SHA-256 verification helpers |
| `UptodownApi.java` | `app/.../UptodownApi.java` | No Android `Base64`/`TextUtils`, standard Java Base64 and `isEmpty` helper |
| `ApkMirrorSource.java` | `app/.../ApkMirrorSource.java` | String status messages, desktop logging, `Host` implemented by `ApkMirrorResolver` |
| `ArchiveInspector.java` | `app/.../ArchiveTypeDetector.java` | Works on `.part` staging files too; no Android logging |

Desktop-only files (`BrowserSession`, `DownloadOrchestrator`, `ApkValidator`,
`ApkSignatureInspector`, `AptoideResolver`, `ApptekaResolver`, `Checksums`,
`SettingsWindow`, `Messages`, `AppInstaller`, `UpdateChecker`, etc.) have no
Android counterpart.

## Syncing a parser

1. Compare the Android file with the desktop copy before changing either side.
2. Port the logic change, not the Android imports.
3. Keep the desktop parser free of `android.*` and `org.json.JSONException`
   Android-only assumptions.
4. Run `./gradlew test` and, for source-specific changes, at least one live
   helper request against the affected site.
5. Mention the Android source file in the commit message when syncing.
