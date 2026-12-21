package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

/** Tries the enabled headless sources and returns one validated APK file. */
final class DownloadOrchestrator {

    static final class Staged {
        final File file;
        final String archiveType;
        final String sourceHost;

        Staged(File file, String archiveType, String sourceHost) {
            this.file = file;
            this.archiveType = archiveType;
            this.sourceHost = sourceHost;
        }
    }

    private final HelperRequest request;
    private final HelperOutput output;
    private final Http http;
    private final File stagingDir;
    private final AtomicInteger candidateCounter = new AtomicInteger();
    private final List<String> failures = new ArrayList<>();
    private final Set<String> urlsSeen = new HashSet<>();

    DownloadOrchestrator(HelperRequest request, HelperOutput output,
                         File requestDir, Http http) {
        this.request = request;
        this.output = output;
        this.http = http;
        this.stagingDir = new File(requestDir, "helper-work");
    }

    Staged resolve() throws IOException {
        if (!stagingDir.isDirectory() && !stagingDir.mkdirs()) {
            throw new IOException("Could not create helper work folder " + stagingDir);
        }
        Staged staged = trySource("Morphe link", () -> tryMorpheWebSearch());
        if (staged == null) {
            staged = trySource("Morphe resolver", () -> tryMorpheResolver());
        }
        if (staged == null) {
            staged = trySource("F-Droid",
                    () -> new FdroidResolver(this, request, http).resolve());
        }
        if (staged == null) {
            staged = trySource("APKPure",
                    () -> new ApkPureResolver(this, request, http).resolve());
        }
        if (staged == null) {
            staged = trySource("Uptodown",
                    () -> new UptodownResolver(this, request).resolve());
        }
        if (staged == null) {
            staged = trySource("APKMirror",
                    () -> new ApkMirrorResolver(this, request, http, output).resolveSearch());
        }
        if (staged == null) {
            throw new IOException(failureSummary());
        }
        return staged;
    }

    private Staged trySource(String name, Callable<Staged> action) {
        try {
            Staged staged = action.call();
            if (staged != null) {
                HelperFiles.log("Source " + name + " delivered "
                        + staged.file.getName());
            }
            return staged;
        } catch (Exception error) {
            String reason = error.getMessage();
            if (reason == null || reason.trim().isEmpty()) {
                reason = error.getClass().getSimpleName();
            }
            HelperFiles.log(name + " failed: " + reason);
            failures.add(name + ": " + HelperOutput.cleanMessage(reason));
            return null;
        }
    }

    private Staged tryMorpheWebSearch() throws IOException {
        if (request.webSearchUrl == null || request.webSearchUrl.isEmpty()) {
            return null;
        }
        output.progress(null, null, "Checking the Morphe link");
        String target = http.finalUrl(request.webSearchUrl.trim());
        return handleUrl(target, "Morphe link");
    }

    private Staged tryMorpheResolver() throws IOException {
        String query = request.packageName + "~" + request.versionOrAny()
                + "~" + request.preferredAbi();
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
                .replace("+", "%20")
                .replace("%7E", "~");
        String api = "https://api.morphe.software/v2/web-search/" + encoded;
        output.progress(null, null, "Asking Morphe's resolver");
        String target = http.resolveMorpheApiRedirect(api);
        if (target == null || target.isEmpty()) {
            throw new IOException("Morphe resolver returned no download page");
        }
        if (request.webSearchUrl != null
                && target.equals(request.webSearchUrl.trim())) {
            return null;
        }
        return handleUrl(target, "Morphe resolver");
    }

    private Staged handleUrl(String rawUrl, String label) throws IOException {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            throw new IOException("Empty link");
        }
        String url = rawUrl.trim();
        if (url.startsWith("//")) {
            url = "https:" + url;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IOException("Unsupported link: " + url);
        }
        synchronized (urlsSeen) {
            if (!urlsSeen.add(url)) {
                throw new IOException("Link was already tried");
            }
        }
        String host = Http.hostOf(url);
        String lower = url.toLowerCase();
        if (isDirectFileUrl(url, host)) {
            return stageFromUrl(url, null, label);
        }
        if (Http.isHost(host, "apkmirror.com")) {
            return new ApkMirrorResolver(this, request, http, output).resolveUrl(url);
        }
        if (Http.isHost(host, "apkpure.com")) {
            return new ApkPureResolver(this, request, http).resolve();
        }
        if (Http.isHost(host, "uptodown.com")) {
            return new UptodownResolver(this, request).resolve();
        }
        if (Http.isHost(host, "f-droid.org")) {
            return new FdroidResolver(this, request, http).resolve();
        }
        throw new IOException("Unsupported link host: " + host);
    }

    private static boolean isDirectFileUrl(String url, String host) {
        String withoutQuery = url;
        int q = withoutQuery.indexOf('?');
        if (q >= 0) {
            withoutQuery = withoutQuery.substring(0, q);
        }
        String lower = withoutQuery.toLowerCase();
        if (lower.endsWith(".apk") || lower.endsWith(".apkm")
                || lower.endsWith(".apks") || lower.endsWith(".xapk")) {
            return true;
        }
        return Http.isHost(host, "d.apkpure.com")
                || Http.isHost(host, "d.apkpure.net")
                || Http.isHost(host, "download.apkpure.com")
                || Http.isHost(host, "dw.uptodown.com")
                || Http.isHost(host, "dw.uptodown.net")
                || Http.isHost(host, "f-droid.org")
                || Http.isHost(host, "objects.githubusercontent.com")
                || Http.isHost(host, "release-assets.githubusercontent.com")
                || (Http.isHost(host, "github.com")
                && url.contains("/releases/download/"));
    }

    /** Downloads, detects the archive type, and validates one candidate. */
    Staged stageFromUrl(String url, String referer, String sourceName) throws IOException {
        int id = candidateCounter.incrementAndGet();
        File part = new File(stagingDir, "candidate-" + id + ".part");
        if (part.exists()) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
        }
        String host = sourceHost(url);
        output.progress(0L, null, "Downloading from " + host);
        http.download(part, url, referer, (done, total) ->
                output.progress(done, total > 0 ? total : null,
                        "Downloading from " + host));
        String type = ArchiveInspector.detect(part);
        if (!ArchiveInspector.isAllowedExtension(type)) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new IOException("Downloaded file is not an APK or split archive");
        }
        File typed = new File(stagingDir, "candidate-" + id + "." + type);
        if (typed.exists()) {
            //noinspection ResultOfMethodCallIgnored
            typed.delete();
        }
        Files.move(part.toPath(), typed.toPath(), StandardCopyOption.REPLACE_EXISTING);
        output.progress(null, null, "Checking the file");
        try {
            ApkValidator.validate(typed, request);
        } catch (IOException error) {
            //noinspection ResultOfMethodCallIgnored
            typed.delete();
            throw error;
        }
        HelperFiles.log("Validated " + type + " from " + host);
        return new Staged(typed, type, host);
    }

    String sourceHost(String url) {
        if (url == null) {
            return "";
        }
        String host = Http.hostOf(url);
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    File deliver(Staged staged) throws IOException {
        if (!request.outputDir.isDirectory() && !request.outputDir.mkdirs()) {
            throw new IOException("Could not create output folder " + request.outputDir);
        }
        File target = new File(request.outputDir,
                outputName(staged.archiveType));
        if (target.exists()) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
        }
        try {
            Files.move(staged.file.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException moveError) {
            Files.copy(staged.file.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            //noinspection ResultOfMethodCallIgnored
            staged.file.delete();
        }
        output.progress(null, null, "Done");
        return target;
    }

    private String outputName(String type) {
        String version = request.versionName == null || request.versionName.isEmpty()
                ? "any" : request.versionName;
        String name = request.packageName + "-" + version + "." + type;
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String failureSummary() {
        if (failures.isEmpty()) {
            return "No APK source could provide the requested build";
        }
        // Prefer the most concrete failure (the last source tried).
        String last = failures.get(failures.size() - 1);
        return "Could not download " + request.packageName
                + (request.versionName == null ? "" : " " + request.versionName)
                + ". " + last;
    }

    void cleanup() {
        deleteRecursively(stagingDir);
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
