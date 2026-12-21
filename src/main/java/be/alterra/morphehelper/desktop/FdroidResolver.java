package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;

/** F-Droid package API source. */
final class FdroidResolver {

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;

    FdroidResolver(DownloadOrchestrator orchestrator, HelperRequest request, Http http) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        String apiUrl = "https://f-droid.org/api/v1/packages/"
                + URLEncoder.encode(request.packageName, "UTF-8");
        String body = http.getText(apiUrl, null);
        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (Exception error) {
            throw new IOException("F-Droid response parse failed", error);
        }
        JSONArray packages = root.optJSONArray("packages");
        if (packages == null || packages.length() == 0) {
            throw new IOException("F-Droid has no packages for this app");
        }

        boolean versionRequested = request.isVersionNameRequested();
        long[] codes = request.validationCodes();
        JSONObject selected = null;
        for (int i = 0; i < packages.length(); i++) {
            JSONObject entry = packages.optJSONObject(i);
            if (entry == null) {
                continue;
            }
            String entryVersion = entry.optString("versionName", "");
            long entryCode = optLong(entry, "versionCode", -1L);
            if (!versionRequested) {
                if (selected == null) {
                    selected = entry;
                }
                continue;
            }
            if (!ApkValidator.sameVersion(entryVersion, request.versionName)) {
                continue;
            }
            if (codes.length > 0 && !contains(codes, entryCode)) {
                continue;
            }
            selected = entry;
            break;
        }

        if (!versionRequested && selected != null) {
            long suggested = optLong(root, "suggestedVersionCode", -1L);
            if (suggested > 0) {
                for (int i = 0; i < packages.length(); i++) {
                    JSONObject entry = packages.optJSONObject(i);
                    if (entry != null && optLong(entry, "versionCode", -1L) == suggested) {
                        selected = entry;
                        break;
                    }
                }
            }
        }
        if (selected == null) {
            throw new IOException(versionRequested
                    ? "Requested version not found on F-Droid"
                    : "No version found on F-Droid");
        }
        long selectedCode = optLong(selected, "versionCode", -1L);
        String apkName = selected.optString("apkName", "").trim();
        if (apkName.isEmpty()) {
            if (selectedCode <= 0) {
                throw new IOException("F-Droid package has no APK");
            }
            apkName = request.packageName + "_" + selectedCode + ".apk";
        }
        return orchestrator.stageFromUrl(
                "https://f-droid.org/repo/" + apkName,
                "https://f-droid.org", "F-Droid");
    }

    private static long optLong(JSONObject object, String key, long fallback) {
        Object value = object.opt(key);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(String.valueOf(value).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    private static boolean contains(long[] values, long target) {
        for (long value : values) {
            if (value == target) {
                return true;
            }
        }
        return false;
    }
}
