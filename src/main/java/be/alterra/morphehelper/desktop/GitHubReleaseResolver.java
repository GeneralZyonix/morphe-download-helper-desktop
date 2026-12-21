package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;


import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

final class GitHubReleaseResolver {

    static final class Candidate {
        final String repo;
        final String tag;
        final String assetName;
        final String assetUrl;
        final String fileType;

        Candidate(String repo, String tag, String assetName, String assetUrl, String fileType) {
            this.repo = repo;
            this.tag = tag;
            this.assetName = assetName;
            this.assetUrl = assetUrl;
            this.fileType = fileType;
        }
    }

    private static final String API = "https://api.github.com";
    private static final String USER_AGENT =
            "Morphe-Download-Helper-Desktop/" + BuildInfo.version();

    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    private GitHubReleaseResolver() {
    }

    static List<Candidate> search(String appName, String pkg, String version,
                                  String fileType, String[] abis) throws IOException {
        return search(appName, pkg, version, fileType, abis, true);
    }

    static List<Candidate> search(String appName, String pkg, String version,
                                  String fileType, String[] abis,
                                  boolean allowPlainFallback) throws IOException {
        return search(appName, pkg, version, fileType, abis, allowPlainFallback,
                null, null);
    }

    static List<Candidate> search(String appName, String pkg, String version,
                                  String fileType, String[] abis,
                                  boolean allowPlainFallback, String githubToken,
                                  List<String> pinnedRepos) throws IOException {
        Set<String> repos = new LinkedHashSet<>();
        if (pinnedRepos != null) {
            for (String pinned : pinnedRepos) {
                String normalized = HelperSettings.normalizePinnedRepo(pinned);
                if (!normalized.isEmpty()) {
                    repos.add(normalized);
                }
            }
            if (!repos.isEmpty()) {
                HelperFiles.log("GitHub pinned repos first: " + String.join(", ", repos));
            }
        }
        // Search the package name in READMEs and the app name in repository
        // names together. Apps distributed only on GitHub often mention the
        // package in the README, and the repository may have been renamed since
        // the patch was written (Myspoti -> Orpheon).
        String token = cleanToken(githubToken);
        ExecutorService searchPool = Executors.newFixedThreadPool(2);
        try {
            Future<List<String>> packageSearch = null;
            Future<List<String>> nameSearch = null;
            if (pkg != null && !pkg.trim().isEmpty()) {
                packageSearch = searchPool.submit(
                        () -> searchRepos(pkg + " in:readme", token));
            }
            if (appName != null && !appName.trim().isEmpty()) {
                nameSearch = searchPool.submit(
                        () -> searchRepos(appName + " in:name", token));
            }
            if (packageSearch != null) {
                try {
                    repos.addAll(packageSearch.get());
                } catch (Exception error) {
                    HelperFiles.log("GitHub package search failed", error);
                }
            }
            if (nameSearch != null) {
                try {
                    repos.addAll(nameSearch.get());
                } catch (Exception error) {
                    HelperFiles.log("GitHub name search failed", error);
                }
            }
        } finally {
            searchPool.shutdownNow();
        }
        if (repos.isEmpty() && appName != null && !appName.trim().isEmpty()) {
            repos.addAll(searchRepos(appName + " in:readme", token));
        }
        HelperFiles.log("GitHub search repos: " + String.join(", ", repos));

        List<Candidate> candidates = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String repo : repos) {
            if (!seen.add(repo)) {
                continue;
            }
            try {
                candidates.addAll(findInRepo(repo, version, fileType, abis,
                        "", allowPlainFallback, token));
            } catch (Exception error) {
                HelperFiles.log("GitHub repo lookup failed: " + repo, error);
            }
            if (candidates.size() >= 8) {
                break;
            }
        }
        return candidates;
    }

    private static String cleanToken(String token) {
        if (token == null) {
            return "";
        }
        String trimmed = token.trim();
        return trimmed.replace("\r", "").replace("\n", "");
    }

    static List<Candidate> findInRepo(String repo, String version, String fileType,
                                      String[] abis) throws IOException {
        return findInRepo(repo, version, fileType, abis, "");
    }

    static List<Candidate> findInRepo(String repo, String version, String fileType,
                                      String[] abis, String assetFilter) throws IOException {
        return findInRepo(repo, version, fileType, abis, assetFilter, true);
    }

    static List<Candidate> findInRepo(String repo, String version, String fileType,
                                      String[] abis, String assetFilter,
                                      boolean allowPlainFallback) throws IOException {
        return findInRepo(repo, version, fileType, abis, assetFilter,
                allowPlainFallback, null);
    }

    static List<Candidate> findInRepo(String repo, String version, String fileType,
                                      String[] abis, String assetFilter,
                                      boolean allowPlainFallback,
                                      String githubToken) throws IOException {
        ReleaseRepo target = ReleaseRepo.parse(repo);
        if (target == null) {
            throw new IOException("Invalid repository: " + repo);
        }
        String url;
        if (target.kind == ReleaseRepo.Kind.GITLAB) {
            url = target.apiBase() + "/projects/"
                    + URLEncoder.encode(target.path, "UTF-8")
                    + "/releases?per_page=100";
        } else if (target.kind == ReleaseRepo.Kind.GITEA) {
            url = target.apiBase() + "/repos/" + target.path
                    + "/releases?limit=50";
        } else {
            url = target.apiBase() + "/repos/" + target.path
                    + "/releases?per_page=100";
        }
        JSONArray releases = getArray(url, target.kind, githubToken);
        List<Candidate> candidates = new ArrayList<>();
        String filter = assetFilter == null ? "" : assetFilter.trim().toLowerCase(Locale.US);
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null || release.optBoolean("draft", false)) {
                continue;
            }
            if (!matchesVersion(release.optString("tag_name"),
                    release.optString("name"), version)) {
                continue;
            }
            Candidate candidate = assetFor(release, target.canonical, fileType, abis,
                    filter, target.kind, allowPlainFallback);
            if (candidate != null) {
                candidates.add(candidate);
                if (noVersion(version)) {
                    break;
                }
            }
        }
        return candidates;
    }

    static Candidate assetFor(JSONObject release, String repo, String fileType,
                                      String[] abis, String assetFilter,
                                      ReleaseRepo.Kind kind) {
        return assetFor(release, repo, fileType, abis, assetFilter, kind, true);
    }

    static Candidate assetFor(JSONObject release, String repo, String fileType,
                                      String[] abis, String assetFilter,
                                      ReleaseRepo.Kind kind,
                                      boolean allowPlainFallback) {
        JSONArray assets;
        if (kind == ReleaseRepo.Kind.GITLAB) {
            JSONObject group = release.optJSONObject("assets");
            assets = group == null ? null : group.optJSONArray("links");
        } else {
            assets = release.optJSONArray("assets");
        }
        if (assets == null) {
            return null;
        }
        String requested = fileType == null ? "" : fileType.toLowerCase(Locale.US);
        String[] order;
        if ("apks".equals(requested)) {
            order = new String[]{"apks", "xapk", "apkm", "apk"};
        } else if ("xapk".equals(requested)) {
            order = new String[]{"xapk", "apks", "apkm", "apk"};
        } else if ("apkm".equals(requested)) {
            order = new String[]{"apkm", "apks", "xapk", "apk"};
        } else {
            order = new String[]{"apk", "apks", "xapk", "apkm"};
        }
        if (!allowPlainFallback && SplitSearchPlan.isSplitType(requested)) {
            order = withoutPlainApk(order);
        }

        for (String extension : order) {
            Candidate best = null;
            int bestScore = -1;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) {
                    continue;
                }
                String name = asset.optString("name", "");
                String url = kind == ReleaseRepo.Kind.GITLAB
                        ? asset.optString("url", "")
                        : asset.optString("browser_download_url", "");
                if (!name.toLowerCase(Locale.US).endsWith("." + extension)
                        || !url.startsWith("https://")) {
                    continue;
                }
                if (!assetFilter.isEmpty()
                        && !name.toLowerCase(Locale.US).contains(assetFilter)) {
                    continue;
                }
                int score = abiScore(name, abis);
                if (score > bestScore) {
                    bestScore = score;
                    best = new Candidate(repo, release.optString("tag_name"), name, url,
                            extension);
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    static int abiScore(String assetName, String[] abis) {
        String name = assetName.toLowerCase(Locale.US);
        boolean arm64 = name.contains("arm64") || name.contains("aarch64")
                || name.contains("armv8");
        boolean arm32 = !arm64 && (name.contains("armv7")
                || name.contains("armeabi") || name.contains("arm"));
        // A universal APK is always usable and should beat an asset for an ABI
        // the device did not list.
        int score = name.contains("universal") ? 2 : 0;
        if (abis != null) {
            int priority = 3;
            for (String abi : abis) {
                String wanted = abi == null ? "" : abi.toLowerCase(Locale.US);
                boolean match = false;
                if (wanted.contains("arm64") || wanted.contains("aarch64")
                        || wanted.contains("armv8")) {
                    match = arm64;
                } else if (wanted.contains("armeabi") || wanted.contains("armv7")
                        || wanted.equals("arm")) {
                    match = arm32;
                } else if (wanted.contains("x86_64") || wanted.equals("x64")) {
                    match = name.contains("x86_64") || name.contains("x64");
                } else if (wanted.equals("x86")) {
                    match = name.contains("x86") && !name.contains("x86_64");
                }
                if (match) {
                    score = Math.max(score, priority);
                }
                priority = Math.max(1, priority - 1);
            }
        }
        return score;
    }

    static boolean matchesVersionTag(String tag, String name, String version) {
        if (noVersion(version)) {
            return true;
        }
        String wanted = normalizeMatch(version);
        if (wanted.isEmpty()) {
            return true;
        }
        if (matchesNormalized(tag, wanted) || matchesNormalized(name, wanted)) {
            return true;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "(?<![0-9A-Za-z])[vV]?(\\d+(?:[._-]\\d+)*"
                        + "(?:[-+][0-9A-Za-z][0-9A-Za-z._-]*)?)")
                .matcher((tag == null ? "" : tag) + " " + (name == null ? "" : name));
        while (matcher.find()) {
            if (matchesNormalized(matcher.group(1), wanted)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesNormalized(String candidate, String wanted) {
        if (candidate == null) {
            return false;
        }
        String normalized = normalizeMatch(candidate);
        if (normalized.isEmpty()) {
            return false;
        }
        if (normalized.equals(wanted)) {
            return true;
        }
        String core = corePart(normalized);
        String wantedCore = corePart(wanted);
        if (!core.equals(wantedCore)) {
            return false;
        }
        String suffix = suffixPart(normalized);
        String wantedSuffix = suffixPart(wanted);
        if (wantedSuffix.equals(suffix)) {
            return true;
        }
        // Stable releases often add a non-version suffix such as
        // v1.2.3-release, v1.2.3-android, or v1.2.3+github.
        return wantedSuffix.isEmpty() && isBenignSuffix(suffix);
    }

    private static boolean isBenignSuffix(String suffix) {
        if (suffix == null || suffix.isEmpty()) {
            return true;
        }
        for (String word : new String[]{"release", "stable", "final", "android",
                "apk", "full", "universal", "github", "debug"}) {
            if (suffix.equals(word) || suffix.startsWith(word + "-")
                    || suffix.startsWith(word + ".")) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeMatch(String value) {
        String result = value == null ? "" : value.trim().toLowerCase(Locale.US);
        while (result.startsWith("v")) {
            result = result.substring(1);
        }
        result = result.replaceAll("(?<=\\d)[_-](?=\\d)", ".");
        return result;
    }

    private static String corePart(String normalized) {
        String core = normalized;
        int cut = indexOfSuffix(core);
        if (cut >= 0) {
            core = core.substring(0, cut);
        }
        String[] parts = core.split("\\.");
        int end = parts.length;
        while (end > 1 && isNumericZero(parts[end - 1])) {
            end--;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > 0) {
                out.append('.');
            }
            out.append(parts[i]);
        }
        return out.toString();
    }

    private static boolean isNumericZero(String part) {
        if (part == null || part.isEmpty()) {
            return false;
        }
        for (int i = 0; i < part.length(); i++) {
            if (part.charAt(i) != '0') {
                return false;
            }
        }
        return true;
    }

    private static String suffixPart(String normalized) {
        int cut = indexOfSuffix(normalized);
        return cut < 0 ? "" : normalized.substring(cut + 1);
    }

    private static int indexOfSuffix(String normalized) {
        int dash = normalized.indexOf('-');
        int plus = normalized.indexOf('+');
        if (dash < 0) {
            return plus;
        }
        if (plus < 0) {
            return dash;
        }
        return Math.min(dash, plus);
    }

    private static boolean matchesVersion(String tag, String name, String version) {
        return matchesVersionTag(tag, name, version);
    }

    private static boolean noVersion(String version) {
        return version == null || version.trim().isEmpty()
                || "any".equalsIgnoreCase(version.trim());
    }

    private static String normalize(String value) {
        String result = value == null ? "" : value.trim().toLowerCase(Locale.US);
        while (result.startsWith("v")) {
            result = result.substring(1);
        }
        return result;
    }

    private static List<String> searchRepos(String query, String githubToken)
            throws IOException {
        String url = API + "/search/repositories?q="
                + URLEncoder.encode(query, "UTF-8") + "&per_page=8";
        HelperFiles.log("GitHub search: " + query);
        JSONObject root = getObject(url, ReleaseRepo.Kind.GITHUB, githubToken);
        JSONArray items = root.optJSONArray("items");
        List<String> repos = new ArrayList<>();
        if (items == null) {
            HelperFiles.log("GitHub search: no items");
            return repos;
        }
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null) {
                String fullName = item.optString("full_name", "");
                if (!fullName.isEmpty()) {
                    repos.add(fullName);
                }
            }
        }
        HelperFiles.log("GitHub search: " + repos.size() + " repo(s)");
        return repos;
    }

    private static JSONObject getObject(String url, ReleaseRepo.Kind kind,
                                        String githubToken) throws IOException {
        String body = get(url, kind, githubToken);
        try {
            return new JSONObject(body);
        } catch (JSONException error) {
            throw new IOException("Repository returned invalid JSON", error);
        }
    }

    private static JSONArray getArray(String url, ReleaseRepo.Kind kind,
                                      String githubToken)
            throws IOException {
        String body = get(url, kind, githubToken);
        try {
            return new JSONArray(body);
        } catch (JSONException error) {
            throw new IOException("Repository returned invalid JSON", error);
        }
    }

    private static String get(String url, ReleaseRepo.Kind kind,
                              String githubToken) throws IOException {
        Request.Builder builder = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", kind == ReleaseRepo.Kind.GITHUB
                        ? "application/vnd.github+json" : "application/json");
        if (kind == ReleaseRepo.Kind.GITHUB) {
            builder.header("X-GitHub-Api-Version", "2022-11-28");
            String token = cleanToken(githubToken);
            if (!token.isEmpty()) {
                builder.header("Authorization", "Bearer " + token);
            }
        }
        Request request = builder.build();
        try (Response response = HTTP.newCall(request).execute()) {
            String body = "";
            ResponseBody responseBody = response.body();
            if (responseBody != null) {
                body = responseBody.string();
            }
            if (!response.isSuccessful()) {
                String detail = "";
                try {
                    detail = new JSONObject(body).optString("message", "");
                } catch (JSONException ignored) {
                }
                throw new IOException("Repository API HTTP " + response.code()
                        + (detail.isEmpty() ? "" : ": " + detail));
            }
            return body;
        }
    }

    private static String[] withoutPlainApk(String[] order) {
        int count = 0;
        for (String extension : order) {
            if (!"apk".equals(extension)) {
                count++;
            }
        }
        String[] splitOnly = new String[count];
        int kept = 0;
        for (String extension : order) {
            if (!"apk".equals(extension)) {
                splitOnly[kept++] = extension;
            }
        }
        return splitOnly;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }
}










