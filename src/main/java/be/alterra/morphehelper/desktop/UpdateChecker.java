package be.alterra.morphehelper.desktop;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Checks the project's public GitHub releases and verifies update downloads. */
final class UpdateChecker {

    static final String REPOSITORY = "GeneralZyonix/morphe-download-helper-desktop";
    static final String DEFAULT_API_BASE = "https://api.github.com";

    interface DownloadProgress {
        void onProgress(long downloadedBytes, long totalBytes);
    }

    static final class Release {
        final String version;
        final String tag;
        final String htmlUrl;
        final String jarName;
        final String jarUrl;
        final String checksumsName;
        final String checksumsUrl;
        final String packageName;
        final String packageUrl;

        Release(String version, String tag, String htmlUrl,
                String jarName, String jarUrl,
                String checksumsName, String checksumsUrl,
                String packageName, String packageUrl) {
            this.version = version;
            this.tag = tag;
            this.htmlUrl = htmlUrl;
            this.jarName = jarName;
            this.jarUrl = jarUrl;
            this.checksumsName = checksumsName;
            this.checksumsUrl = checksumsUrl;
            this.packageName = packageName;
            this.packageUrl = packageUrl;
        }
    }

    private final String apiBase;
    private final OkHttpClient client;

    UpdateChecker() {
        this(DEFAULT_API_BASE, new OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .build());
    }

    UpdateChecker(String apiBase, OkHttpClient client) {
        String trimmed = apiBase == null ? DEFAULT_API_BASE : apiBase.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        this.apiBase = trimmed;
        this.client = client;
    }

    static String stripVersionPrefix(String value) {
        String text = value == null ? "" : value.trim();
        if (text.startsWith("v") || text.startsWith("V")) {
            text = text.substring(1);
        }
        return text;
    }

    static int compareVersions(String left, String right) {
        String a = stripVersionPrefix(left);
        String b = stripVersionPrefix(right);
        String coreA = a;
        String preA = "";
        int dashA = coreA.indexOf('-');
        if (dashA >= 0) {
            preA = coreA.substring(dashA + 1);
            coreA = coreA.substring(0, dashA);
        }
        int plusA = coreA.indexOf('+');
        if (plusA >= 0) {
            coreA = coreA.substring(0, plusA);
        }
        String coreB = b;
        String preB = "";
        int dashB = coreB.indexOf('-');
        if (dashB >= 0) {
            preB = coreB.substring(dashB + 1);
            coreB = coreB.substring(0, dashB);
        }
        int plusB = coreB.indexOf('+');
        if (plusB >= 0) {
            coreB = coreB.substring(0, plusB);
        }
        String[] partsA = coreA.split("\\.");
        String[] partsB = coreB.split("\\.");
        int count = Math.max(partsA.length, partsB.length);
        for (int i = 0; i < count; i++) {
            long numberA = parseNumber(i < partsA.length ? partsA[i] : "0");
            long numberB = parseNumber(i < partsB.length ? partsB[i] : "0");
            if (numberA != numberB) {
                return numberA < numberB ? -1 : 1;
            }
        }
        if (preA.isEmpty() && preB.isEmpty()) {
            return 0;
        }
        if (preA.isEmpty()) {
            return 1;
        }
        if (preB.isEmpty()) {
            return -1;
        }
        return preA.compareToIgnoreCase(preB);
    }

    private static long parseNumber(String part) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < part.length(); i++) {
            char ch = part.charAt(i);
            if (ch >= '0' && ch <= '9') {
                digits.append(ch);
            } else {
                break;
            }
        }
        if (digits.length() == 0) {
            return 0L;
        }
        try {
            return Long.parseLong(digits.toString());
        } catch (NumberFormatException ignored) {
            return Long.MAX_VALUE;
        }
    }

    /** Returns the latest published release, or null when the repo has no release yet. */
    Release checkLatest() throws IOException {
        Request request = new Request.Builder()
                .url(apiBase + "/repos/" + REPOSITORY + "/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Morphe-Download-Helper-Desktop/" + BuildInfo.version())
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            int code = response.code();
            if (code == 404) {
                return null;
            }
            String body = response.body() == null ? "" : response.body().string();
            if (code == 403 || code == 429) {
                throw new IOException("GitHub update check rate limited (HTTP " + code + ")");
            }
            if (code < 200 || code >= 300) {
                throw new IOException("GitHub update check HTTP " + code);
            }
            JSONObject root = new JSONObject(body);
            String tag = root.optString("tag_name", "").trim();
            if (tag.isEmpty()) {
                throw new IOException("Latest release has no tag");
            }
            String version = stripVersionPrefix(tag);
            JSONArray assets = root.optJSONArray("assets");
            String jarName = "";
            String jarUrl = "";
            String checksumsName = "";
            String checksumsUrl = "";
            String packageName = "";
            String packageUrl = "";
            String preferredJar = "MorpheDownloadHelperDesktop-v" + version + ".jar";
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) {
                        continue;
                    }
                    String name = asset.optString("name", "");
                    String url = asset.optString("browser_download_url", "");
                    if (name.equalsIgnoreCase(preferredJar)
                            || (jarName.isEmpty() && name.startsWith("MorpheDownloadHelperDesktop")
                            && name.toLowerCase(Locale.US).endsWith(".jar"))) {
                        jarName = name;
                        jarUrl = url;
                    } else if (name.equalsIgnoreCase("SHA256SUMS.txt")) {
                        checksumsName = name;
                        checksumsUrl = url;
                    } else if (name.equalsIgnoreCase(
                            "MorpheDownloadHelperDesktop-v" + version + "-package.zip")
                            || (packageName.isEmpty()
                            && name.startsWith("MorpheDownloadHelperDesktop-v")
                            && name.toLowerCase(Locale.US).endsWith("-package.zip"))) {
                        packageName = name;
                        packageUrl = url;
                    }
                }
            }
            if (jarUrl.isEmpty()) {
                throw new IOException("Latest release has no downloadable jar asset");
            }
            if (checksumsUrl.isEmpty()) {
                throw new IOException("Latest release has no SHA256SUMS.txt asset");
            }
            return new Release(version, tag, root.optString("html_url", ""),
                    jarName, jarUrl, checksumsName, checksumsUrl,
                    packageName, packageUrl);
        }
    }

    static String checksumFor(String sumsText, String fileName) {
        if (sumsText == null || fileName == null) {
            return null;
        }
        Pattern linePattern = Pattern.compile("^([0-9a-fA-F]{64})\\s+\\*?(.+)$");
        String wanted = new File(fileName).getName();
        for (String rawLine : sumsText.split("\\r?\\n")) {
            String line = rawLine.trim();
            Matcher matcher = linePattern.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            String name = new File(matcher.group(2).trim()).getName();
            if (name.equalsIgnoreCase(wanted)) {
                return matcher.group(1).toLowerCase(Locale.US);
            }
        }
        return null;
    }

    File downloadAndVerify(Release release, File tempDir, DownloadProgress progress)
            throws IOException {
        if (!tempDir.isDirectory() && !tempDir.mkdirs()) {
            throw new IOException("Could not create update download folder " + tempDir);
        }
        String sumsText = downloadText(release.checksumsUrl);
        String expected = checksumFor(sumsText, release.jarName);
        if (expected == null) {
            throw new IOException("SHA256SUMS.txt has no entry for " + release.jarName);
        }
        File target = new File(tempDir, release.jarName);
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (Exception error) {
            throw new IOException("SHA-256 unavailable", error);
        }
        Request request = new Request.Builder()
                .url(release.jarUrl)
                .header("User-Agent", "Morphe-Download-Helper-Desktop/" + BuildInfo.version())
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Update download HTTP " + response.code());
            }
            ResponseBody body = response.body();
            if (body == null) {
                throw new IOException("Update download was empty");
            }
            long total = body.contentLength();
            long downloaded = 0L;
            byte[] buffer = new byte[64 * 1024];
            try (InputStream input = body.byteStream();
                 FileOutputStream output = new FileOutputStream(target)) {
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    downloaded += read;
                    if (progress != null) {
                        progress.onProgress(downloaded, total);
                    }
                }
            }
            StringBuilder actual = new StringBuilder();
            for (byte value : digest.digest()) {
                actual.append(String.format(Locale.US, "%02x", value & 0xff));
            }
            if (!expected.equals(actual.toString())) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                throw new IOException("Update checksum mismatch");
            }
            HelperFiles.log("Downloaded update " + release.jarName + " size=" + downloaded
                    + " sha256=" + actual);
            return target;
        }
    }

    private String downloadText(String url) throws IOException {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "Morphe-Download-Helper-Desktop/" + BuildInfo.version())
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new IOException("Checksum download HTTP " + response.code());
            }
            return body.string();
        }
    }
}
