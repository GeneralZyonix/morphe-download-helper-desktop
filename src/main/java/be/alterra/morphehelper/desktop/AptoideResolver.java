package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;

/** Aptoide public API source (search/version list, getApp, APK download). */
final class AptoideResolver {

    private static final String API = "https://ws75.aptoide.com/api/7";

    static final class Info {
        final long versionCode;
        final String versionName;
        final String md5;
        final String path;

        Info(long versionCode, String versionName, String md5, String path) {
            this.versionCode = versionCode;
            this.versionName = versionName == null ? "" : versionName;
            this.md5 = md5 == null ? "" : md5;
            this.path = path == null ? "" : path;
        }
    }

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;
    private final HelperOutput output;

    AptoideResolver(DownloadOrchestrator orchestrator, HelperRequest request,
                    Http http, HelperOutput output) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
        this.output = output;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        output.progress(null, null, "Searching Aptoide");
        String pkg = request.packageName;
        Info selected = null;
        IOException lastError = null;
        try {
            String listUrl = API + "/listAppVersions?package_name="
                    + URLEncoder.encode(pkg, "UTF-8") + "&limit=100";
            String body = http.getText(listUrl, "https://www.aptoide.com/");
            Info info = selectVersion(body, pkg, request.versionName,
                    request.preferredCode());
            if (info != null) {
                selected = info;
            }
        } catch (IOException error) {
            lastError = error;
            HelperFiles.log("Aptoide version list failed", error);
        }
        if (selected == null) {
            try {
                String appUrl = API + "/getApp?package_name="
                        + URLEncoder.encode(pkg, "UTF-8");
                if (request.isVersionNameRequested()) {
                    // getApp without a vercode only returns the latest build;
                    // only use it when it matches the requested version.
                    appUrl = API + "/getApp?package_name="
                            + URLEncoder.encode(pkg, "UTF-8");
                }
                String body = http.getText(appUrl, "https://www.aptoide.com/");
                Info latest = parseGetApp(body, pkg, request.versionName,
                        request.preferredCode());
                if (latest != null && !latest.path.isEmpty()) {
                    selected = latest;
                }
            } catch (IOException error) {
                lastError = error;
                HelperFiles.log("Aptoide getApp failed", error);
            }
        }
        if (selected == null) {
            try {
                String searchUrl = API + "/apps/search?query="
                        + URLEncoder.encode(pkg, "UTF-8") + "&limit=50";
                String body = http.getText(searchUrl, "https://www.aptoide.com/");
                Info found = selectFromSearch(body, pkg, request.versionName,
                        request.preferredCode());
                if (found != null && !found.path.isEmpty()) {
                    selected = found;
                }
            } catch (IOException error) {
                lastError = error;
                HelperFiles.log("Aptoide search failed", error);
            }
        }
        if (selected == null) {
            if (lastError != null) {
                throw new IOException("Aptoide: " + message(lastError), lastError);
            }
            throw new IOException(request.isVersionNameRequested()
                    ? "Requested version not found on Aptoide"
                    : "No matching app on Aptoide");
        }
        // listAppVersions entries omit the download path; resolve it via getApp
        // with the exact version code.
        String path = selected.path;
        String md5 = selected.md5;
        if (path.isEmpty() && selected.versionCode > 0) {
            String appUrl = API + "/getApp?package_name="
                    + URLEncoder.encode(pkg, "UTF-8")
                    + "&vercode=" + selected.versionCode;
            String appBody = http.getText(appUrl, "https://www.aptoide.com/");
            Info resolved = parseGetApp(appBody, pkg, selected.versionName,
                    selected.versionCode);
            if (resolved == null || resolved.path.isEmpty()) {
                throw new IOException("Aptoide returned no download URL");
            }
            path = resolved.path;
            if (!resolved.md5.isEmpty()) {
                md5 = resolved.md5;
            }
        }
        if (path.isEmpty()) {
            throw new IOException("Aptoide returned no download URL");
        }
        HelperFiles.log("Aptoide selected " + pkg + " version=" + selected.versionName
                + " code=" + selected.versionCode
                + " md5=" + (md5.isEmpty() ? "" : md5));
        DownloadOrchestrator.Staged staged = orchestrator.stageFromUrl(
                path, "https://www.aptoide.com/", "Aptoide");
        Checksums.require(staged.file, "MD5", md5, "Aptoide MD5 mismatch");
        return staged;
    }

    static Info selectVersion(String json, String pkg, String version,
                              long preferredCode) {
        try {
            JSONObject root = new JSONObject(json);
            JSONArray list = root.optJSONArray("list");
            if (list == null) {
                return null;
            }
            Info best = null;
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null || !matchesPackage(item, pkg)) {
                    continue;
                }
                JSONObject file = item.optJSONObject("file");
                if (file == null) {
                    continue;
                }
                long code = file.optLong("vercode", -1L);
                String name = file.optString("vername", "");
                if (!matchesVersion(name, code, version, preferredCode)) {
                    continue;
                }
                Info candidate = new Info(code, name,
                        file.optString("md5sum", ""), file.optString("path", ""));
                if (best == null || candidate.versionCode > best.versionCode) {
                    best = candidate;
                }
            }
            return best;
        } catch (Exception error) {
            return null;
        }
    }

    static Info parseGetApp(String json, String pkg, String version,
                            long preferredCode) throws IOException {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject nodes = root.optJSONObject("nodes");
            JSONObject meta = nodes == null ? null : nodes.optJSONObject("meta");
            JSONObject data = meta == null || meta.optJSONObject("data") == null
                    ? null : meta.optJSONObject("data");
            JSONObject info = data;
            if (info == null && root.optJSONObject("data") != null) {
                info = root.optJSONObject("data");
            }
            if (info == null) {
                return null;
            }
            String foundPkg = info.optString("package", "");
            if (!pkg.equalsIgnoreCase(foundPkg)) {
                return null;
            }
            JSONObject file = info.optJSONObject("file");
            if (file == null) {
                return null;
            }
            long code = file.optLong("vercode", -1L);
            String name = file.optString("vername", "");
            if (!matchesVersion(name, code, version, preferredCode)) {
                return null;
            }
            return new Info(code, name, file.optString("md5sum", ""),
                    file.optString("path", ""));
        } catch (org.json.JSONException error) {
            throw new IOException("Invalid Aptoide JSON", error);
        }
    }

    static Info selectFromSearch(String json, String pkg, String version,
                                 long preferredCode) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject datalist = root.optJSONObject("datalist");
            JSONArray list = datalist == null ? null : datalist.optJSONArray("list");
            if (list == null) {
                return null;
            }
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null || !matchesPackage(item, pkg)) {
                    continue;
                }
                JSONObject file = item.optJSONObject("file");
                if (file == null) {
                    continue;
                }
                long code = file.optLong("vercode", -1L);
                String name = file.optString("vername", "");
                if (matchesVersion(name, code, version, preferredCode)) {
                    return new Info(code, name, file.optString("md5sum", ""),
                            file.optString("path", ""));
                }
            }
            return null;
        } catch (Exception error) {
            return null;
        }
    }

    private static boolean matchesPackage(JSONObject item, String pkg) {
        return pkg != null && pkg.equalsIgnoreCase(item.optString("package", ""));
    }

    private static boolean matchesVersion(String name, long code, String version,
                                          long preferredCode) {
        if (preferredCode > 0 && code > 0) {
            return code == preferredCode;
        }
        if (version == null || version.trim().isEmpty()) {
            return true;
        }
        return ApkValidator.sameVersion(name, version);
    }

    private static String message(Throwable error) {
        String text = error == null ? null : error.getMessage();
        return text == null || text.isEmpty()
                ? (error == null ? "unknown" : error.getClass().getSimpleName()) : text;
    }
}
