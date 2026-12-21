package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parsed {@code request.json} from Morphe Desktop protocol v1. */
final class HelperRequest {

    final int protocolVersion;
    final String requestId;
    final String callerName;
    final String callerVersion;
    final String packageName;
    final String appName;
    final String appColor;
    final String versionName;
    final long[] versionCodes;
    final long deviceVersionCode;
    final int minSdk;
    final String[] compatibleVersionNames;
    final String[] supportedAbis;
    final String formFactor;
    final String fileType;
    final boolean allowSplitArchive;
    final boolean stockInstallRequired;
    final String webSearchUrl;
    final String fallbackWebUrl;
    final File outputDir;

    HelperRequest(int protocolVersion, String requestId, String callerName,
                  String callerVersion, String packageName, String appName,
                  String appColor, String versionName, long[] versionCodes,
                  long deviceVersionCode, int minSdk,
                  String[] compatibleVersionNames, String[] supportedAbis,
                  String formFactor, String fileType, boolean allowSplitArchive,
                  boolean stockInstallRequired, String webSearchUrl,
                  String fallbackWebUrl, File outputDir) {
        this.protocolVersion = protocolVersion;
        this.requestId = requestId;
        this.callerName = callerName;
        this.callerVersion = callerVersion;
        this.packageName = packageName;
        this.appName = appName;
        this.appColor = appColor;
        this.versionName = versionName;
        this.versionCodes = versionCodes;
        this.deviceVersionCode = deviceVersionCode;
        this.minSdk = minSdk;
        this.compatibleVersionNames = compatibleVersionNames;
        this.supportedAbis = supportedAbis;
        this.formFactor = formFactor;
        this.fileType = fileType;
        this.allowSplitArchive = allowSplitArchive;
        this.stockInstallRequired = stockInstallRequired;
        this.webSearchUrl = webSearchUrl;
        this.fallbackWebUrl = fallbackWebUrl;
        this.outputDir = outputDir;
    }

    static HelperRequest load(File requestFile) throws IOException {
        JSONObject root;
        try {
            root = new JSONObject(HelperFiles.readString(requestFile));
        } catch (Exception error) {
            throw new IOException("Could not parse request.json", error);
        }

        String packageName = optString(root, "packageName");
        if (packageName == null || packageName.isEmpty()) {
            throw new IOException("request.json has no packageName");
        }
        String output = optString(root, "outputDir");
        if (output == null || output.isEmpty()) {
            throw new IOException("request.json has no outputDir");
        }

        JSONObject caller = root.optJSONObject("caller");
        String callerName = caller == null ? "" : caller.optString("name", "");
        String callerVersion = caller == null ? "" : caller.optString("version", "");

        String appName = optString(root, "appName");
        if (appName == null || appName.isEmpty()) {
            appName = packageName;
        }

        String versionName = optString(root, "versionName");
        long deviceCode = optLong(root, "deviceVersionCode", -1L);
        int minSdk = (int) optLong(root, "minSdk", -1L);
        String fileType = optString(root, "fileType");
        if (fileType != null) {
            fileType = fileType.trim().toLowerCase(Locale.US);
            if (fileType.isEmpty()) {
                fileType = null;
            }
        }
        String formFactor = optString(root, "formFactor");
        if (formFactor == null || formFactor.trim().isEmpty()) {
            formFactor = "mobile";
        } else {
            formFactor = formFactor.trim().toLowerCase(Locale.US);
        }

        return new HelperRequest(
                root.optInt("protocolVersion", 1),
                optString(root, "requestId"),
                callerName,
                callerVersion,
                packageName,
                appName,
                optString(root, "appColor"),
                versionName,
                parseLongArray(root.optJSONArray("versionCodes")),
                deviceCode,
                minSdk,
                parseStringArray(root.optJSONArray("compatibleVersionNames")),
                parseStringArray(root.optJSONArray("supportedAbis")),
                formFactor,
                fileType,
                root.optBoolean("allowSplitArchive", false),
                root.optBoolean("stockInstallRequired", false),
                optString(root, "webSearchUrl"),
                optString(root, "fallbackWebUrl"),
                new File(output));
    }

    /**
     * Android's helper prefers the device-specific build code when Morphe
     * supplies one; otherwise every build code for the requested version is
     * accepted.
     */
    long[] validationCodes() {
        if (deviceVersionCode > 0) {
            return new long[]{deviceVersionCode};
        }
        return versionCodes == null ? new long[0] : versionCodes;
    }

    long preferredCode() {
        long[] codes = validationCodes();
        return codes.length == 0 ? -1L : codes[0];
    }

    String preferredAbi() {
        return supportedAbis.length == 0 ? "arm64-v8a" : supportedAbis[0];
    }

    String versionOrAny() {
        return versionName == null || versionName.isEmpty() ? "any" : versionName;
    }

    boolean prefersSplitArchive() {
        return isSplitType(fileType);
    }

    boolean acceptsPlainApk() {
        return !prefersSplitArchive();
    }

    boolean isVersionNameRequested() {
        return versionName != null && !versionName.isEmpty();
    }

    /**
     * Builds an attempt for one of Morphe's compatibleVersionNames. The
     * compatible version has its own build codes that Morphe did not supply,
     * so only its version name is enforced.
     */
    HelperRequest withVersionFallback(String compatibleVersionName) {
        return new HelperRequest(protocolVersion, requestId, callerName,
                callerVersion, packageName, appName, appColor,
                compatibleVersionName, new long[0], -1L, minSdk,
                new String[0], supportedAbis, formFactor, fileType,
                allowSplitArchive, stockInstallRequired,
                webSearchUrl, fallbackWebUrl, outputDir);
    }

    static boolean isSplitType(String value) {
        if (value == null) {
            return false;
        }
        String lower = value.trim().toLowerCase(Locale.US);
        return "apkm".equals(lower) || "apks".equals(lower) || "xapk".equals(lower);
    }

    static boolean isSplitArchiveName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".apkm") || lower.endsWith(".apks")
                || lower.endsWith(".xapk");
    }

    private static String optString(JSONObject root, String key) {
        if (!root.has(key) || root.isNull(key)) {
            return null;
        }
        String value = root.optString(key, null);
        if (value == null) {
            return null;
        }
        value = value.trim();
        return value.isEmpty() ? null : value;
    }

    private static long optLong(JSONObject root, String key, long fallback) {
        if (!root.has(key) || root.isNull(key)) {
            return fallback;
        }
        Object value = root.opt(key);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static long[] parseLongArray(JSONArray array) {
        if (array == null || array.length() == 0) {
            return new long[0];
        }
        List<Long> values = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            Object item = array.opt(i);
            if (item instanceof Number) {
                values.add(((Number) item).longValue());
            } else if (item != null) {
                try {
                    values.add(Long.parseLong(String.valueOf(item).trim()));
                } catch (NumberFormatException ignored) {
                    // Ignore malformed build codes rather than refusing the request.
                }
            }
        }
        long[] result = new long[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = values.get(i);
        }
        return result;
    }

    private static String[] parseStringArray(JSONArray array) {
        if (array == null || array.length() == 0) {
            return new String[0];
        }
        List<String> values = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            String value = array.optString(i, "").trim();
            if (!value.isEmpty()) {
                values.add(value);
            }
        }
        return values.toArray(new String[0]);
    }
}
