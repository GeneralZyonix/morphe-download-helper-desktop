package be.alterra.morphehelper.desktop;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Appteka store source: HTML search and app-page JSON-in-HTML parsing. */
final class ApptekaResolver {

    private static final String BASE = "https://appteka.store";

    static final class AppInfo {
        final String appId;
        final String packageName;
        final String label;
        final String versionName;
        final long versionCode;
        final int sdkVersion;
        final String sha1;
        final String link;

        AppInfo(String appId, String packageName, String label, String versionName,
                long versionCode, int sdkVersion, String sha1, String link) {
            this.appId = appId == null ? "" : appId;
            this.packageName = packageName == null ? "" : packageName;
            this.label = label == null ? "" : label;
            this.versionName = versionName == null ? "" : versionName;
            this.versionCode = versionCode;
            this.sdkVersion = sdkVersion;
            this.sha1 = sha1 == null ? "" : sha1;
            this.link = link == null ? "" : link;
        }
    }

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;
    private final HelperOutput output;

    ApptekaResolver(DownloadOrchestrator orchestrator, HelperRequest request,
                    Http http, HelperOutput output) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
        this.output = output;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        output.progress(null, null, "Searching Appteka");
        List<String> ids = findSearchIds(request.packageName, request.appName);
        if (ids.isEmpty()) {
            throw new IOException("No matching app on Appteka");
        }
        HelperFiles.log("Appteka search candidates: " + ids);
        AppInfo fallback = null;
        Set<String> seen = new LinkedHashSet<>();
        List<String> queue = new ArrayList<>(ids);
        boolean packageFound = false;
        int fetched = 0;
        while (!queue.isEmpty() && fetched < 12) {
            String id = queue.remove(0);
            if (id == null || id.isEmpty() || !seen.add(id)) {
                continue;
            }
            fetched++;
            String pageUrl = BASE + "/app/" + id;
            String html;
            try {
                html = http.getText(pageUrl, BASE + "/");
            } catch (IOException error) {
                HelperFiles.log("Appteka page failed: " + pageUrl, error);
                continue;
            }
            AppInfo info = parseAppPage(html, id);
            if (info == null) {
                continue;
            }
            if (!request.packageName.equalsIgnoreCase(info.packageName)) {
                continue;
            }
            packageFound = true;
            if (matchesRequest(info)) {
                if (labelMatchesAppName(info.label)) {
                    return download(info, pageUrl);
                }
                if (fallback == null) {
                    fallback = info;
                }
            }
            String alternate = findVersionAppId(html, request);
            if (alternate != null && !alternate.equals(id)) {
                queue.add(0, alternate);
            }
            if (fallback != null && fetched >= 4) {
                break;
            }
        }
        if (fallback != null) {
            return download(fallback, BASE + "/app/" + fallback.appId);
        }
        throw new IOException(packageFound
                ? "Requested version not found on Appteka"
                : "No matching app on Appteka");
    }

    private DownloadOrchestrator.Staged download(AppInfo info, String referer)
            throws IOException {
        if (info.link.isEmpty()) {
            throw new IOException("Appteka returned no download link");
        }
        HelperFiles.log("Appteka selected " + info.packageName + " " + info.versionName
                + " (" + info.versionCode + ") label=" + info.label);
        DownloadOrchestrator.Staged staged = orchestrator.stageFromUrl(
                info.link, referer, "Appteka");
        Checksums.require(staged.file, "SHA-1", info.sha1, "Appteka SHA-1 mismatch");
        return staged;
    }

    private List<String> findSearchIds(String pkg, String appName) throws IOException {
        List<String> ids = searchIds(pkg);
        if (!ids.isEmpty()) {
            return ids;
        }
        if (appName != null && !appName.trim().isEmpty()
                && !appName.equalsIgnoreCase(pkg)) {
            return searchIds(appName);
        }
        return ids;
    }

    private List<String> searchIds(String query) throws IOException {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>();
        }
        String url = BASE + "/search?q="
                + URLEncoder.encode(query.trim(), "UTF-8");
        String html = http.getText(url, null);
        return findAppIds(html, 12);
    }

    static List<String> findAppIds(String html, int limit) {
        List<String> ids = new ArrayList<>();
        if (html == null || html.isEmpty()) {
            return ids;
        }
        Matcher preferred = Pattern.compile(
                "href=\"/app/([A-Za-z0-9]+)\\?from=search").matcher(html);
        Matcher all = Pattern.compile("href=\"/app/([A-Za-z0-9]+)").matcher(html);
        collectIds(preferred, ids, limit);
        if (ids.isEmpty()) {
            collectIds(all, ids, limit);
        } else if (ids.size() < limit) {
            // include remaining results without duplicates
            Matcher extra = all;
            while (extra.find() && ids.size() < limit) {
                String id = extra.group(1);
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    private static void collectIds(Matcher matcher, List<String> ids, int limit) {
        while (matcher.find() && ids.size() < limit) {
            String id = matcher.group(1);
            if (!ids.contains(id)) {
                ids.add(id);
            }
        }
    }

    static AppInfo parseAppPage(String html, String appId) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        String decoded = html.replace("\\\"", "\"")
                .replace("\\/", "/")
                .replace("\\u0026", "&")
                .replace("\\u003d", "=");
        String pkg = field(decoded, "package", "\"([^\"]+)\"");
        if (pkg == null || pkg.isEmpty()) {
            return null;
        }
        String versionName = field(decoded, "ver_name", "\"([^\"]+)\"");
        String versionCodeText = field(decoded, "ver_code", "(\\d+)");
        String sdkText = field(decoded, "sdk_version", "(\\d+)");
        String sha1 = field(decoded, "sha1", "\"([0-9a-fA-F]{40})\"");
        String label = field(decoded, "label", "\"([^\"]+)\"");
        String link = field(decoded, "link",
                "\"(https://appteka\\.store/download/[^\"]+)\"");
        if (link != null) {
            link = link.replace("\\u0026", "&").replace("\\/", "/").trim();
            while (link.endsWith("\\")) {
                link = link.substring(0, link.length() - 1);
            }
        }
        long versionCode = -1L;
        if (versionCodeText != null) {
            try {
                versionCode = Long.parseLong(versionCodeText.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        int sdkVersion = -1;
        if (sdkText != null) {
            try {
                sdkVersion = Integer.parseInt(sdkText.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return new AppInfo(appId,
                Http.decodeHtml(pkg), label == null ? "" : Http.decodeHtml(label),
                versionName == null ? "" : Http.decodeHtml(versionName),
                versionCode, sdkVersion, sha1 == null ? "" : sha1,
                link == null ? "" : link);
    }

    /** Finds an older version's app id from the page's embedded versions array. */
    static String findVersionAppId(String html, HelperRequest request) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        String decoded = html.replace("\\\"", "\"")
                .replace("\\/", "/")
                .replace("\\u0026", "&");
        Matcher matcher = Pattern.compile(
                "\\{\\s*\"app_id\"\\s*:\\s*\"([A-Za-z0-9]+)\"\\s*,\\s*"
                        + "\"ver_name\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*"
                        + "\"ver_code\"\\s*:\\s*(\\d+)").matcher(decoded);
        while (matcher.find()) {
            String id = matcher.group(1);
            String name = Http.decodeHtml(matcher.group(2));
            long code;
            try {
                code = Long.parseLong(matcher.group(3));
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (matchesVersion(name, code, request.versionName,
                    request.preferredCode())) {
                return id;
            }
        }
        return null;
    }

    private boolean matchesRequest(AppInfo info) {
        return matchesVersion(info.versionName, info.versionCode,
                request.versionName, request.preferredCode());
    }

    static boolean matchesVersion(String name, long code, String version,
                                  long preferredCode) {
        if (preferredCode > 0 && code > 0) {
            return code == preferredCode;
        }
        if (version == null || version.trim().isEmpty()) {
            return true;
        }
        return ApkValidator.sameVersion(name, version);
    }

    private boolean labelMatchesAppName(String label) {
        if (label == null || request.appName == null) {
            return false;
        }
        String wanted = request.appName.trim().toLowerCase(Locale.US);
        String actual = label.trim().toLowerCase(Locale.US);
        return !wanted.isEmpty() && (actual.equals(wanted)
                || actual.replace(" ", "").equals(wanted.replace(" ", "")));
    }

    private static String field(String html, String key, String valuePattern) {
        Matcher matcher = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*" + valuePattern)
                .matcher(html);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1);
    }
}
