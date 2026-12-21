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

    static final String SOURCE_MANUAL = "manual";
    static final String SOURCE_MORPHE = "morphe";
    static final String SOURCE_APKMIRROR = "apkmirror";
    static final String SOURCE_APKPURE = "apkpure";
    static final String SOURCE_APKCUBE = "apkcube";
    static final String SOURCE_APTOIDE = "aptoide";
    static final String SOURCE_APPTEKA = "appteka";
    static final String SOURCE_UPTODOWN = "uptodown";
    static final String SOURCE_FDROID = "fdroid";
    static final String SOURCE_GITHUB = "github";

    static final List<String> ALL_SOURCES = Arrays.asList(
            SOURCE_MANUAL, SOURCE_MORPHE, SOURCE_APKMIRROR, SOURCE_APKPURE,
            SOURCE_APKCUBE, SOURCE_APTOIDE, SOURCE_APPTEKA, SOURCE_UPTODOWN,
            SOURCE_FDROID, SOURCE_GITHUB);

    final List<String> sourceOrder = new ArrayList<>(ALL_SOURCES);
    final Set<String> disabledSources = new LinkedHashSet<>();
    final List<String> manualLinks = new ArrayList<>();
    String githubToken = "";
    final List<String> githubPinnedRepos = new ArrayList<>();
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
    String installDir = "";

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
        settings.installDir = root.optString("installDir", "").trim();
        JSONArray manual = root.optJSONArray("manualLinks");
        if (manual != null) {
            for (int i = 0; i < manual.length(); i++) {
                addUnique(settings.manualLinks, normalizeManualLink(manual.optString(i, "")));
            }
        }
        settings.githubToken = root.optString("githubToken", "").trim();
        JSONArray pinned = root.optJSONArray("githubPinnedRepos");
        if (pinned != null) {
            for (int i = 0; i < pinned.length(); i++) {
                addUnique(settings.githubPinnedRepos,
                        normalizePinnedRepo(pinned.optString(i, "")));
            }
        }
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
        root.put("manualLinks", new JSONArray(manualLinks));
        root.put("githubToken", githubToken == null ? "" : githubToken.trim());
        root.put("githubPinnedRepos", new JSONArray(githubPinnedRepos));
        root.put("installDir", installDir == null ? "" : installDir.trim());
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
        manualLinks.clear();
        for (String link : other.manualLinks) {
            addUnique(manualLinks, normalizeManualLink(link));
        }
        githubToken = other.githubToken == null ? "" : other.githubToken.trim();
        githubPinnedRepos.clear();
        for (String repo : other.githubPinnedRepos) {
            addUnique(githubPinnedRepos, normalizePinnedRepo(repo));
        }
        installDir = other.installDir == null ? "" : other.installDir.trim();
    }

    private static void addUnique(List<String> target, String value) {
        if (value != null && !value.isEmpty() && !target.contains(value)) {
            target.add(value);
        }
    }

    static String normalizeManualLink(String value) {
        String text = value == null ? "" : value.trim();
        if (text.startsWith("//")) {
            text = "https:" + text;
        }
        String lower = text.toLowerCase(Locale.US);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return text;
        }
        return "";
    }

    /** Parses one manual URL per line, dropping blanks, duplicates, and non-HTTP lines. */
    static List<String> parseManualLinks(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        for (String line : text.split("\\r?\\n")) {
            addUnique(result, normalizeManualLink(line));
        }
        return result;
    }

    static String normalizePinnedRepo(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || text.contains(" ") || text.contains("\t")) {
            return "";
        }
        ReleaseRepo repo = ReleaseRepo.parse(text);
        if (repo == null || repo.kind != ReleaseRepo.Kind.GITHUB) {
            return "";
        }
        return repo.canonical;
    }

    /** Parses one owner/repo or GitHub URL per line, dropping invalid/duplicate entries. */
    static List<String> parsePinnedRepos(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        for (String line : text.split("\\r?\\n")) {
            addUnique(result, normalizePinnedRepo(line));
        }
        return result;
    }

    boolean hasGithubToken() {
        return githubToken != null && !githubToken.trim().isEmpty();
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
            case SOURCE_MANUAL:
                return Messages.t("source.manual.name");
            case SOURCE_MORPHE:
                return Messages.t("source.morphe.name");
            case SOURCE_APKMIRROR:
                return Messages.t("source.apkmirror.name");
            case SOURCE_APKPURE:
                return Messages.t("source.apkpure.name");
            case SOURCE_APKCUBE:
                return Messages.t("source.apkcube.name");
            case SOURCE_APTOIDE:
                return Messages.t("source.aptoide.name");
            case SOURCE_APPTEKA:
                return Messages.t("source.appteka.name");
            case SOURCE_UPTODOWN:
                return Messages.t("source.uptodown.name");
            case SOURCE_FDROID:
                return Messages.t("source.fdroid.name");
            case SOURCE_GITHUB:
                return Messages.t("source.github.name");
            default:
                return key;
        }
    }

    static String description(String key) {
        switch (key) {
            case SOURCE_MANUAL:
                return Messages.t("source.manual.desc");
            case SOURCE_MORPHE:
                return Messages.t("source.morphe.desc");
            case SOURCE_APKMIRROR:
                return Messages.t("source.apkmirror.desc");
            case SOURCE_APKPURE:
                return Messages.t("source.apkpure.desc");
            case SOURCE_APKCUBE:
                return Messages.t("source.apkcube.desc");
            case SOURCE_APTOIDE:
                return Messages.t("source.aptoide.desc");
            case SOURCE_APPTEKA:
                return Messages.t("source.appteka.desc");
            case SOURCE_UPTODOWN:
                return Messages.t("source.uptodown.desc");
            case SOURCE_FDROID:
                return Messages.t("source.fdroid.desc");
            case SOURCE_GITHUB:
                return Messages.t("source.github.desc");
            default:
                return "";
        }
    }
}
