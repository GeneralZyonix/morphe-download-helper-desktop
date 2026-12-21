package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.Map;

/** APKPure direct endpoint and mobile version API source. */
final class ApkPureResolver {

    private static final String API =
            "https://tapi.pureapk.com/v3/get_app_his_version";

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;

    ApkPureResolver(DownloadOrchestrator orchestrator, HelperRequest request, Http http) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        if (request.prefersSplitArchive()) {
            return resolveKind(true);
        }
        IOException plainError = null;
        try {
            return resolveKind(false);
        } catch (IOException error) {
            plainError = error;
        }
        if (request.allowSplitArchive) {
            try {
                return resolveKind(true);
            } catch (IOException splitError) {
                throw new IOException("APKPure plain failed: "
                        + message(plainError) + "; split failed: " + message(splitError));
            }
        }
        throw plainError;
    }

    private DownloadOrchestrator.Staged resolveKind(boolean split) throws IOException {
        IOException directError = null;
        IOException apiError = null;
        boolean hasCode = request.preferredCode() > 0;
        if (hasCode) {
            try {
                return direct(split);
            } catch (IOException error) {
                directError = error;
            }
            try {
                return api(split);
            } catch (IOException error) {
                apiError = error;
            }
        } else {
            try {
                return api(split);
            } catch (IOException error) {
                apiError = error;
            }
            try {
                return direct(split);
            } catch (IOException error) {
                directError = error;
            }
        }
        throw new IOException("APKPure " + (split ? "split" : "plain")
                + " failed (API: " + message(apiError)
                + "; direct: " + message(directError) + ")");
    }

    private DownloadOrchestrator.Staged direct(boolean split) throws IOException {
        String base = split
                ? "https://d.apkpure.com/b/XAPK/"
                : "https://d.apkpure.com/b/APK/";
        String url = base + request.packageName + versionQuery();
        return orchestrator.stageFromUrl(url, null, "APKPure");
    }

    private String versionQuery() {
        long code = request.preferredCode();
        if (code > 0) {
            return "?versionCode=" + code;
        }
        if (request.isVersionNameRequested()) {
            try {
                return "?version="
                        + URLEncoder.encode(request.versionName, "UTF-8");
            } catch (Exception ignored) {
            }
        }
        return "?version=latest";
    }

    private DownloadOrchestrator.Staged api(boolean split) throws IOException {
        String url = API + "?package_name="
                + URLEncoder.encode(request.packageName, "UTF-8") + "&hl=en";
        Map<String, String> headers = Http.headers(
                "User-Agent", "APKPure/3.20.0 (Android 14)",
                "Ual-Access-Businessid", "projecta",
                "Ual-Access-ProjectA", "{\"device_info\":{\"os_ver\":\"34\"}}",
                "Accept", "application/json");
        String body = http.getText(url, null, headers);
        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (Exception error) {
            throw new IOException("APKPure API returned invalid JSON", error);
        }
        JSONArray list = root.optJSONArray("version_list");
        if (list == null || list.length() == 0) {
            throw new IOException("APKPure API returned no versions");
        }
        long[] codes = request.validationCodes();
        ApkPureAssets.Asset best = ApkPureAssets.pick(
                list, request.versionName, codes, split);
        if (best == null) {
            throw new IOException(split
                    ? "No split archive found for this version on APKPure"
                    : "Requested version not found on APKPure");
        }
        if (best.split() && !split && !request.allowSplitArchive) {
            throw new IOException("APKPure only has a split archive for this version");
        }
        if (best.url == null || best.url.isEmpty()) {
            throw new IOException("APKPure asset has no URL");
        }
        return orchestrator.stageFromUrl(best.url, "https://apkpure.com/", "APKPure");
    }

    private static String message(Throwable error) {
        if (error == null) {
            return "not tried";
        }
        String text = error.getMessage();
        return text == null || text.isEmpty() ? error.getClass().getSimpleName() : text;
    }
}
