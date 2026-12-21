package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Persistent user settings for the desktop helper. */
final class HelperSettings {

    static final String SOURCE_MORPHE = "morphe";
    static final String SOURCE_APKMIRROR = "apkmirror";
    static final String SOURCE_APKPURE = "apkpure";
    static final String SOURCE_APKCUBE = "apkcube";
    static final String SOURCE_UPTODOWN = "uptodown";
    static final String SOURCE_FDROID = "fdroid";
    static final String SOURCE_GITHUB = "github";

    static final List<String> ALL_SOURCES = Arrays.asList(
            SOURCE_MORPHE, SOURCE_APKMIRROR, SOURCE_APKPURE, SOURCE_APKCUBE,
            SOURCE_UPTODOWN, SOURCE_FDROID, SOURCE_GITHUB);

    final List<String> sourceOrder = new ArrayList<>(ALL_SOURCES);
    final Set<String> disabledSources = new LinkedHashSet<>();
    boolean multiConnectionDownloads = true;
    int maxConnections = 4;
    boolean browserVerification = true;
    boolean cacheEnabled = true;
    int cacheMaxAgeDays = 30;
    int cacheMaxSizeMb = 1024;
    String themeMode = ThemePalette.MODE_SYSTEM;
    String themeAccent = ThemePalette.ACCENT_AURORA;
    String themeSchemeHex = "";
    boolean themeTintSurfaces = true;
    boolean virusTotalEnabled = false;
    String virusTotalApiKey = "";
    boolean virusTotalUploadUnknown = false;
    String uiLanguage = "system";

    private HelperSettings() {
    }

    static HelperSettings defaults() {
        return new HelperSettings();
    }

    static File file() {
        return new File(HelperPaths.dataDir(), "settings.json");
    }

    static HelperSettings load() {
        File file = file();
        if (!file.isFile()) {
            return defaults();
        }
        try {
            return parse(HelperFiles.readString(file));
        } catch (Exception error) {
            HelperFiles.log("Could not read settings; using defaults", error);
            return defaults();
        }
    }

    static HelperSettings parse(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        HelperSettings settings = defaults();
        settings.sourceOrder.clear();
        JSONArray order = root.optJSONArray("sourceOrder");
        if (order != null) {
            for (int i = 0; i < order.length(); i++) {
                String key = order.optString(i, "").trim().toLowerCase(Locale.US);
                if (ALL_SOURCES.contains(key) && !settings.sourceOrder.contains(key)) {
                    settings.sourceOrder.add(key);
                }
            }
        }
        for (String key : ALL_SOURCES) {
            if (!settings.sourceOrder.contains(key)) {
                settings.sourceOrder.add(key);
            }
        }
        JSONArray disabled = root.optJSONArray("disabledSources");
        if (disabled != null) {
            for (int i = 0; i < disabled.length(); i++) {
                String key = disabled.optString(i, "").trim().toLowerCase(Locale.US);
                if (ALL_SOURCES.contains(key)) {
                    settings.disabledSources.add(key);
                }
            }
        }
        settings.multiConnectionDownloads = root.optBoolean(
                "multiConnectionDownloads", settings.multiConnectionDownloads);
        settings.maxConnections = clampConnections(
                root.optInt("maxConnections", settings.maxConnections));
        settings.browserVerification = root.optBoolean(
                "browserVerification", settings.browserVerification);
        settings.cacheEnabled = root.optBoolean("cacheEnabled", settings.cacheEnabled);
        settings.cacheMaxAgeDays = Math.max(1, Math.min(365,
                root.optInt("cacheMaxAgeDays", settings.cacheMaxAgeDays)));
        settings.cacheMaxSizeMb = Math.max(64, Math.min(102400,
                root.optInt("cacheMaxSizeMb", settings.cacheMaxSizeMb)));
        settings.themeMode = ThemePalette.normalizeMode(
                root.optString("themeMode", settings.themeMode));
        settings.themeAccent = root.optString("themeAccent", settings.themeAccent);
        if (!ThemePalette.ACCENTS.contains(settings.themeAccent)) {
            settings.themeAccent = ThemePalette.ACCENT_AURORA;
        }
        settings.themeSchemeHex = ThemePalette.normalizeHex(
                root.optString("themeSchemeHex", ""));
        settings.themeTintSurfaces = root.optBoolean(
                "themeTintSurfaces", settings.themeTintSurfaces);
        settings.virusTotalEnabled = root.optBoolean(
                "virusTotalEnabled", settings.virusTotalEnabled);
        settings.virusTotalApiKey = root.optString(
                "virusTotalApiKey", settings.virusTotalApiKey).trim();
        settings.virusTotalUploadUnknown = root.optBoolean(
                "virusTotalUploadUnknown", settings.virusTotalUploadUnknown);
        settings.uiLanguage = normalizeLanguage(
                root.optString("uiLanguage", settings.uiLanguage));
        return settings;
    }

    String toJson() {
        JSONObject root = new JSONObject();
        root.put("sourceOrder", new JSONArray(sourceOrder));
        root.put("disabledSources", new JSONArray(disabledSources));
        root.put("multiConnectionDownloads", multiConnectionDownloads);
        root.put("maxConnections", clampConnections(maxConnections));
        root.put("browserVerification", browserVerification);
        root.put("cacheEnabled", cacheEnabled);
        root.put("cacheMaxAgeDays", Math.max(1, Math.min(365, cacheMaxAgeDays)));
        root.put("cacheMaxSizeMb", Math.max(64, Math.min(102400, cacheMaxSizeMb)));
        root.put("themeMode", ThemePalette.normalizeMode(themeMode));
        root.put("themeAccent", ThemePalette.ACCENTS.contains(themeAccent)
                ? themeAccent : ThemePalette.ACCENT_AURORA);
        root.put("themeSchemeHex", ThemePalette.normalizeHex(themeSchemeHex));
        root.put("themeTintSurfaces", themeTintSurfaces);
        root.put("virusTotalEnabled", virusTotalEnabled);
        root.put("virusTotalApiKey", virusTotalApiKey == null ? "" : virusTotalApiKey.trim());
        root.put("virusTotalUploadUnknown", virusTotalUploadUnknown);
        root.put("uiLanguage", normalizeLanguage(uiLanguage));
        return root.toString(2);
    }

    void save() throws IOException {
        HelperFiles.writeStringAtomic(file(), toJson());
    }

    void replaceWith(HelperSettings other) {
        sourceOrder.clear();
        sourceOrder.addAll(other.sourceOrder);
        disabledSources.clear();
        disabledSources.addAll(other.disabledSources);
        multiConnectionDownloads = other.multiConnectionDownloads;
        maxConnections = clampConnections(other.maxConnections);
        browserVerification = other.browserVerification;
        cacheEnabled = other.cacheEnabled;
        cacheMaxAgeDays = Math.max(1, Math.min(365, other.cacheMaxAgeDays));
        cacheMaxSizeMb = Math.max(64, Math.min(102400, other.cacheMaxSizeMb));
        themeMode = ThemePalette.normalizeMode(other.themeMode);
        themeAccent = ThemePalette.ACCENTS.contains(other.themeAccent)
                ? other.themeAccent : ThemePalette.ACCENT_AURORA;
        themeSchemeHex = ThemePalette.normalizeHex(other.themeSchemeHex);
        themeTintSurfaces = other.themeTintSurfaces;
        virusTotalEnabled = other.virusTotalEnabled;
        virusTotalApiKey = other.virusTotalApiKey == null
                ? "" : other.virusTotalApiKey.trim();
        virusTotalUploadUnknown = other.virusTotalUploadUnknown;
        uiLanguage = normalizeLanguage(other.uiLanguage);
    }

    static String normalizeLanguage(String value) {
        String key = value == null ? "system" : value.trim().toLowerCase(Locale.US);
        if ("system".equals(key) || "en".equals(key) || "nl".equals(key)
                || "de".equals(key) || "fr".equals(key) || "es".equals(key)) {
            return key;
        }
        return "system";
    }

    boolean hasVirusTotalKey() {
        return virusTotalApiKey != null && !virusTotalApiKey.trim().isEmpty();
    }

    boolean virusTotalActive() {
        return virusTotalEnabled && hasVirusTotalKey();
    }

    void resetToDefaults() {
        replaceWith(defaults());
    }

    boolean isSourceEnabled(String key) {
        return sourceOrder.contains(key) && !disabledSources.contains(key);
    }

    List<String> enabledSources() {
        List<String> result = new ArrayList<>();
        for (String key : sourceOrder) {
            if (!disabledSources.contains(key)) {
                result.add(key);
            }
        }
        return result;
    }

    void setSourceEnabled(String key, boolean enabled) {
        if (!ALL_SOURCES.contains(key)) {
            return;
        }
        if (enabled) {
            disabledSources.remove(key);
        } else {
            disabledSources.add(key);
        }
    }

    void moveSource(String key, int delta) {
        int index = sourceOrder.indexOf(key);
        int target = index + delta;
        if (index < 0 || target < 0 || target >= sourceOrder.size()) {
            return;
        }
        sourceOrder.remove(index);
        sourceOrder.add(target, key);
    }

    static int clampConnections(int value) {
        return Math.max(2, Math.min(8, value));
    }

    static String displayName(String key) {
        switch (key) {
            case SOURCE_MORPHE:
                return "Morphe link & resolver";
            case SOURCE_APKMIRROR:
                return "APKMirror";
            case SOURCE_APKPURE:
                return "APKPure";
            case SOURCE_APKCUBE:
                return "APKCube";
            case SOURCE_UPTODOWN:
                return "Uptodown";
            case SOURCE_FDROID:
                return "F-Droid";
            case SOURCE_GITHUB:
                return "GitHub releases";
            default:
                return key;
        }
    }

    static String description(String key) {
        switch (key) {
            case SOURCE_MORPHE:
                return "Exact link supplied by Morphe plus its public resolver";
            case SOURCE_APKMIRROR:
                return "Exact release page; uses browser verification if challenged";
            case SOURCE_APKPURE:
                return "Direct APK/XAPK endpoint and mobile version API";
            case SOURCE_APKCUBE:
                return "APKCube catalogue (experimental browser flow)";
            case SOURCE_UPTODOWN:
                return "Mobile API with exact file IDs and SHA-256";
            case SOURCE_FDROID:
                return "F-Droid package repository";
            case SOURCE_GITHUB:
                return "GitHub release assets matched by package/version";
            default:
                return "";
        }
    }
}
