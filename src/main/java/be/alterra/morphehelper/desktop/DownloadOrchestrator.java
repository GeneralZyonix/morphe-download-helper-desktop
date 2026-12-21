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

/** Tries the configured sources and returns one validated APK file. */
final class DownloadOrchestrator {

    static final class Staged {
        final File file;
        final String archiveType;
        final String sourceHost;
        final boolean fromCache;

        Staged(File file, String archiveType, String sourceHost) {
            this(file, archiveType, sourceHost, false);
        }

        Staged(File file, String archiveType, String sourceHost, boolean fromCache) {
            this.file = file;
            this.archiveType = archiveType;
            this.sourceHost = sourceHost;
            this.fromCache = fromCache;
        }
    }

    private final HelperRequest request;
    private final HelperOutput output;
    private final Http http;
    private final HelperSettings settings;
    private final File stagingDir;
    private final AtomicInteger candidateCounter = new AtomicInteger();
    private final List<String> failures = new ArrayList<>();
    private final Set<String> urlsSeen = new HashSet<>();
    private final Set<String> downloadedUrls = new HashSet<>();
    private final List<String> browserCandidates = new ArrayList<>();
    private BrowserSession browser;

    DownloadOrchestrator(HelperRequest request, HelperOutput output,
                         File requestDir, Http http, HelperSettings settings) {
        this.request = request;
        this.output = output;
        this.http = http;
        this.settings = settings == null ? HelperSettings.defaults() : settings;
        this.stagingDir = new File(requestDir, "helper-work");
    }

    HelperSettings settings() {
        return settings;
    }

    Staged resolve() throws IOException {
        if (!stagingDir.isDirectory() && !stagingDir.mkdirs()) {
            throw new IOException("Could not create helper work folder " + stagingDir);
        }
        Staged staged = null;
        staged = trySource("Cache", () -> tryCache());
        if (staged != null) {
            return staged;
        }
        for (String source : settings.enabledSources()) {
            staged = tryConfiguredSource(source);
            if (staged != null) {
                return staged;
            }
        }
        if (staged == null && settings.browserVerification
                && !browserCandidates.isEmpty()) {
            staged = trySource("Browser verification", () -> tryBrowserFallback());
        }
        if (staged == null) {
            throw new IOException(failureSummary());
        }
        return staged;
    }

    private BrowserSession ensureBrowser() throws IOException {
        if (!settings.browserVerification) {
            throw new IOException("Browser verification is disabled");
        }
        if (browser != null && browser.isOpen()) {
            return browser;
        }
        if (BrowserSession.findBrowser() == null) {
            throw new IOException("No Chrome, Edge, Chromium, or Brave browser found");
        }
        output.progress(null, null, "Opening browser verification");
        HelperFiles.log("Opening browser for source verification");
        BrowserSession session = new BrowserSession(HelperPaths.browserProfileDir(),
                message -> output.progress(null, null, message));
        session.open();
        browser = session;
        http.useBrowser(browser);
        return browser;
    }

    static boolean errorNeedsBrowser(IOException error) {
        if (error == null) {
            return false;
        }
        String message = error.getMessage() == null ? "" : error.getMessage();
        if (message.startsWith("Downloaded ")
                || message.startsWith("Uptodown SHA-256 mismatch")) {
            return false;
        }
        Throwable current = error;
        while (current != null) {
            if (current instanceof Http.StatusException) {
                int code = ((Http.StatusException) current).code;
                if (code == 403 || code == 429 || code == 503) {
                    return true;
                }
            }
            current = current.getCause();
        }
        String lower = message.toLowerCase(java.util.Locale.US);
        return lower.contains("browser") || lower.contains("http 403")
                || lower.contains("http 429") || lower.contains("http 503")
                || lower.contains("cloudflare") || lower.contains("challenge")
                || lower.contains("blocked");
    }

    private Staged tryConfiguredSource(String source) {
        switch (source) {
            case HelperSettings.SOURCE_MANUAL:
                return trySource("Manual link", () -> tryManualLinks());
            case HelperSettings.SOURCE_MORPHE: {
                Staged staged = trySource("Morphe link", () -> tryMorpheWebSearch());
                if (staged == null) {
                    staged = trySource("Morphe resolver", () -> tryMorpheResolver());
                }
                return staged;
            }
            case HelperSettings.SOURCE_APKMIRROR:
                return trySource("APKMirror", () -> {
                    try {
                        return new ApkMirrorResolver(this, request, http, output)
                                .resolveSearch();
                    } catch (IOException error) {
                        if (!settings.browserVerification || !errorNeedsBrowser(error)) {
                            throw error;
                        }
                        HelperFiles.log("APKMirror needs browser verification; opening browser");
                        ensureBrowser();
                        return new ApkMirrorResolver(this, request, http, output)
                                .resolveSearch();
                    }
                });
            case HelperSettings.SOURCE_APKPURE:
                return trySource("APKPure", () -> {
                    try {
                        return new ApkPureResolver(this, request, http, output, null)
                                .resolve();
                    } catch (IOException error) {
                        if (!settings.browserVerification || !errorNeedsBrowser(error)) {
                            throw error;
                        }
                        HelperFiles.log("APKPure needs browser verification; opening browser");
                        return new ApkPureResolver(this, request, http, output, ensureBrowser())
                                .resolveWithBrowser();
                    }
                });
            case HelperSettings.SOURCE_APKCUBE:
                return trySource("APKCube", () -> {
                    try {
                        return new ApkCubeResolver(this, request, http, output, null)
                                .resolve();
                    } catch (IOException error) {
                        if (!settings.browserVerification || !errorNeedsBrowser(error)) {
                            throw error;
                        }
                        HelperFiles.log("APKCube needs browser verification; opening browser");
                        return new ApkCubeResolver(this, request, http, output, ensureBrowser())
                                .resolveWithBrowser();
                    }
                });
            case HelperSettings.SOURCE_APTOIDE:
                return trySource("Aptoide",
                        () -> new AptoideResolver(this, request, http, output).resolve());
            case HelperSettings.SOURCE_APPTEKA:
                return trySource("Appteka",
                        () -> new ApptekaResolver(this, request, http, output).resolve());
            case HelperSettings.SOURCE_UPTODOWN:
                return trySource("Uptodown", () -> {
                    try {
                        return new UptodownResolver(this, request, output, null)
                                .resolve();
                    } catch (IOException error) {
                        if (!settings.browserVerification || !errorNeedsBrowser(error)) {
                            throw error;
                        }
                        HelperFiles.log("Uptodown needs browser verification; opening browser");
                        return new UptodownResolver(this, request, output, ensureBrowser())
                                .resolve();
                    }
                });
            case HelperSettings.SOURCE_FDROID:
                return trySource("F-Droid",
                        () -> new FdroidResolver(this, request, http).resolve());
            case HelperSettings.SOURCE_GITHUB:
                return trySource("GitHub",
                        () -> new GitHubResolver(this, request, http).resolve());
            default:
                return null;
        }
    }

    private Staged tryCache() {
        if (!settings.cacheEnabled) {
            HelperFiles.log("Cache: disabled");
            return null;
        }
        CacheStore.Cached cached = CacheStore.lookup(request, settings);
        if (cached == null) {
            HelperFiles.log("Cache: miss for " + request.packageName + " "
                    + request.versionOrAny());
            return null;
        }
        int id = candidateCounter.incrementAndGet();
        File staged = new File(stagingDir, "cached-" + id + "." + cached.archiveType);
        try {
            Files.copy(cached.file.toPath(), staged.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            ApkValidator.Result result = ApkValidator.validate(staged, request);
            output.progress(null, null, "Using validated cached APK");
            HelperFiles.log("Cache hit for " + request.packageName
                    + " " + request.versionOrAny()
                    + " source=" + cached.sourceHost
                    + " archiveType=" + result.archiveType
                    + " package=" + result.metadata.packageName
                    + " version=" + result.metadata.versionName
                    + " versionCode=" + result.metadata.versionCode
                    + " minSdk=" + result.metadata.minSdk
                    + " size=" + staged.length()
                    + " sha256=" + HelperFiles.sha256(staged));
            return new Staged(staged, cached.archiveType, cached.sourceHost, true);
        } catch (Exception error) {
            HelperFiles.log("Cached APK was no longer valid", error);
            //noinspection ResultOfMethodCallIgnored
            staged.delete();
            return null;
        }
    }

    private Staged tryBrowserFallback() throws IOException {
        if (browserCandidates.isEmpty()) {
            return null;
        }
        HelperFiles.log("Browser fallback: candidates=" + browserCandidates
                + " browserVerification=" + settings.browserVerification);
        ensureBrowser();
        urlsSeen.clear();
        List<String> candidates = new ArrayList<>(browserCandidates);
        IOException last = null;
        for (String candidate : candidates) {
            try {
                Staged staged = handleUrl(candidate, "Browser");
                if (staged != null) {
                    return staged;
                }
            } catch (Exception error) {
                last = error instanceof IOException ? (IOException) error
                        : new IOException(error.getMessage(), error);
                HelperFiles.log("Browser link failed", error);
            }
        }
        throw new IOException("Browser verification could not find the APK"
                + (last == null || last.getMessage() == null
                ? "" : ": " + last.getMessage()), last);
    }

    private Staged tryManualLinks() throws IOException {
        if (settings.manualLinks.isEmpty()) {
            HelperFiles.log("Manual links: none configured");
            return null;
        }
        output.progress(null, null, "Trying manual links");
        IOException last = null;
        for (String raw : settings.manualLinks) {
            String link = HelperSettings.normalizeManualLink(raw);
            if (link.isEmpty()) {
                continue;
            }
            try {
                HelperFiles.log("Trying manual link " + link);
                Staged staged;
                if (isSupportedPageHost(link)) {
                    staged = handleUrl(link, "Manual link");
                } else {
                    // Manual links may redirect to a CDN or use a path without
                    // a file extension (for example telegram.org/dl/android/apk).
                    // Download directly and let ApkValidator verify the content.
                    staged = stageFromUrl(link, null, "Manual link");
                }
                if (staged != null) {
                    return staged;
                }
            } catch (Exception error) {
                last = error instanceof IOException
                        ? (IOException) error
                        : new IOException(error.getMessage(), error);
                HelperFiles.log("Manual link failed: " + link, error);
            }
        }
        if (last != null) {
            throw last;
        }
        throw new IOException("No valid manual links configured");
    }

    private static boolean isSupportedPageHost(String url) {
        String host = Http.hostOf(url);
        return Http.isHost(host, "apkmirror.com")
                || Http.isHost(host, "apkpure.com")
                || Http.isHost(host, "apkcube.com")
                || Http.isHost(host, "uptodown.com")
                || Http.isHost(host, "aptoide.com")
                || Http.isHost(host, "appteka.store")
                || Http.isHost(host, "f-droid.org")
                || Http.isHost(host, "github.com")
                || Http.isHost(host, "gitlab.com")
                || Http.isHost(host, "codeberg.org");
    }

    private static String sourceKeyFor(String label) {
        if (label == null) {
            return null;
        }
        if (label.startsWith("Manual")) {
            return HelperSettings.SOURCE_MANUAL;
        }
        if (label.startsWith("Morphe")) {
            return HelperSettings.SOURCE_MORPHE;
        }
        if (label.startsWith("APKMirror")) {
            return HelperSettings.SOURCE_APKMIRROR;
        }
        if (label.startsWith("APKPure")) {
            return HelperSettings.SOURCE_APKPURE;
        }
        if (label.startsWith("APKCube")) {
            return HelperSettings.SOURCE_APKCUBE;
        }
        if (label.startsWith("Aptoide")) {
            return HelperSettings.SOURCE_APTOIDE;
        }
        if (label.startsWith("Appteka")) {
            return HelperSettings.SOURCE_APPTEKA;
        }
        if (label.startsWith("Uptodown")) {
            return HelperSettings.SOURCE_UPTODOWN;
        }
        if (label.startsWith("F-Droid")) {
            return HelperSettings.SOURCE_FDROID;
        }
        if (label.startsWith("GitHub")) {
            return HelperSettings.SOURCE_GITHUB;
        }
        return null;
    }

    private Staged trySource(String name, Callable<Staged> action) {
        String sourceKey = sourceKeyFor(name);
        long started = System.currentTimeMillis();
        HelperFiles.log("Trying source " + name
                + (sourceKey == null ? "" : " [" + sourceKey + "]"));
        try {
            Staged staged = action.call();
            long elapsed = System.currentTimeMillis() - started;
            if (staged != null) {
                HelperFiles.log("Source " + name + " delivered "
                        + staged.file.getName() + " in " + elapsed + " ms");
                if (sourceKey != null) {
                    SourceHealth.recordSuccess(sourceKey, elapsed);
                }
            } else {
                HelperFiles.log("Source " + name + " returned no file in "
                        + elapsed + " ms");
            }
            return staged;
        } catch (Exception error) {
            long elapsed = System.currentTimeMillis() - started;
            String reason = error.getMessage();
            if (reason == null || reason.trim().isEmpty()) {
                reason = error.getClass().getSimpleName();
            }
            HelperFiles.log(name + " failed after " + elapsed + " ms ("
                    + error.getClass().getSimpleName() + "): " + reason);
            failures.add(name + ": " + HelperOutput.cleanMessage(reason));
            if (sourceKey != null) {
                SourceHealth.recordFailure(sourceKey, reason, elapsed);
            }
            return null;
        }
    }

    private Staged tryMorpheWebSearch() throws IOException {
        if (request.webSearchUrl == null || request.webSearchUrl.isEmpty()) {
            return null;
        }
        output.progress(null, null, "Checking the Morphe link");
        String target = http.finalUrl(request.webSearchUrl.trim());
        rememberBrowserCandidate(target);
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
        rememberBrowserCandidate(target);
        return handleUrl(target, "Morphe resolver");
    }

    private void rememberBrowserCandidate(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        String host = Http.hostOf(url);
        if (Http.isHost(host, "apkmirror.com") || Http.isHost(host, "apkpure.com")
                || Http.isHost(host, "uptodown.com") || Http.isHost(host, "apkcube.com")
                || Http.isHost(host, "aptoide.com") || Http.isHost(host, "appteka.store")) {
            if (!browserCandidates.contains(url)) {
                browserCandidates.add(url);
            }
        }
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
        if (isDirectFileUrl(url, host)) {
            return stageFromUrl(url, null, label);
        }
        rememberBrowserCandidate(url);
        if (Http.isHost(host, "apkmirror.com")) {
            return new ApkMirrorResolver(this, request, http, output).resolveUrl(url);
        }
        if (Http.isHost(host, "apkpure.com")) {
            return new ApkPureResolver(this, request, http, output, browser).resolve();
        }
        if (Http.isHost(host, "apkcube.com")) {
            return new ApkCubeResolver(this, request, http, output, browser).resolve();
        }
        if (Http.isHost(host, "aptoide.com")) {
            return new AptoideResolver(this, request, http, output).resolve();
        }
        if (Http.isHost(host, "appteka.store")) {
            return new ApptekaResolver(this, request, http, output).resolve();
        }
        if (Http.isHost(host, "uptodown.com")) {
            return new UptodownResolver(this, request, output, browser).resolve();
        }
        if (Http.isHost(host, "f-droid.org")) {
            return new FdroidResolver(this, request, http).resolve();
        }
        if (Http.isHost(host, "github.com") || Http.isHost(host, "gitlab.com")
                || Http.isHost(host, "codeberg.org")) {
            ReleaseRepo repo = ReleaseRepo.parse(url);
            if (repo != null) {
                return new GitHubResolver(this, request, http).resolveRepo(repo);
            }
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
                || Http.isHost(host, "pool.apk.aptoide.com")
                || Http.isHost(host, "dw.uptodown.com")
                || Http.isHost(host, "dw.uptodown.net")
                || Http.isHost(host, "f-droid.org")
                || Http.isHost(host, "apkcf.com")
                || Http.isHost(host, "objects.githubusercontent.com")
                || Http.isHost(host, "release-assets.githubusercontent.com")
                || (Http.isHost(host, "github.com")
                && url.contains("/releases/download/"));
    }

    /** Downloads, detects the archive type, and validates one candidate. */
    Staged stageFromUrl(String url, String referer, String sourceName) throws IOException {
        return stageFromUrl(url, referer, sourceName, true);
    }

    Staged stageFromUrl(String url, String referer, String sourceName,
                        boolean allowBrowserDownload) throws IOException {
        synchronized (downloadedUrls) {
            if (downloadedUrls.contains(url)) {
                throw new IOException("This download link was already downloaded and rejected");
            }
        }
        int id = candidateCounter.incrementAndGet();
        File part = new File(stagingDir, "candidate-" + id + ".part");
        if (part.exists()) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
        }
        String host = sourceHost(url);
        output.progress(0L, null, "Downloading from " + host);
        try {
            http.download(part, url, referer, (done, total) ->
                    output.progress(done, total > 0 ? total : null,
                            "Downloading from " + host));
        } catch (IOException downloadError) {
            if (!allowBrowserDownload || browser == null || !browser.isOpen()
                    || !isBrowserProtectedHost(Http.hostOf(url))) {
                throw downloadError;
            }
            HelperFiles.log("HTTP download failed; trying the browser session",
                    downloadError);
            output.progress(0L, null, "Downloading from " + host + " (browser)");
            File browserDir = new File(stagingDir, "browser-download-" + id);
            File browserFile = browser.download(url, referer, browserDir,
                    (done, total) -> output.progress(done,
                            total > 0 ? total : null,
                            "Downloading from " + host + " (browser)"));
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            moveWithRetry(browserFile, part);
        }
        synchronized (downloadedUrls) {
            downloadedUrls.add(url);
        }
        return validateStagedPart(part, id, host);
    }

    /** Validates a file already produced by the browser (for example APKCube). */
    Staged stageLocalFile(File downloaded, String sourceName) throws IOException {
        if (downloaded == null || !downloaded.isFile()) {
            throw new IOException("Downloaded file is missing");
        }
        int id = candidateCounter.incrementAndGet();
        File part = new File(stagingDir, "local-" + id + ".part");
        moveWithRetry(downloaded, part);
        return validateStagedPart(part, id, sourceName);
    }

    /**
     * Chrome on Windows can keep the just-finished download file handle open
     * for a moment; retry the move/copy instead of failing the request.
     */
    private static void moveWithRetry(File source, File target) throws IOException {
        IOException last = null;
        for (int attempt = 1; attempt <= 20; attempt++) {
            try {
                Files.move(source.toPath(), target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (IOException moveError) {
                last = moveError;
                try {
                    Files.copy(source.toPath(), target.toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                    //noinspection ResultOfMethodCallIgnored
                    source.delete();
                    return;
                } catch (IOException copyError) {
                    last = copyError;
                    try {
                        Thread.sleep(250L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw last == null ? new IOException("Could not move downloaded file") : last;
    }

    private static String magicHex(File file) {
        try (java.io.InputStream input = new java.io.FileInputStream(file)) {
            byte[] bytes = new byte[16];
            int read = input.read(bytes);
            if (read <= 0) {
                return "";
            }
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < read; i++) {
                out.append(String.format(java.util.Locale.US, "%02x", bytes[i] & 0xff));
                if (i + 1 < read) {
                    out.append(' ');
                }
            }
            return out.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private Staged validateStagedPart(File part, int id, String host)
            throws IOException {
        String type = ArchiveInspector.detect(part);
        if (!ArchiveInspector.isAllowedExtension(type)) {
            HelperFiles.log("Downloaded file is not an APK/archive: name="
                    + part.getName() + " size=" + part.length()
                    + " magic=" + magicHex(part));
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
            ApkValidator.Result result = ApkValidator.validate(typed, request);
            String sha256 = HelperFiles.sha256(typed);
            HelperFiles.log("Validated " + type + " from " + host
                    + ": package=" + result.metadata.packageName
                    + " version=" + result.metadata.versionName
                    + " versionCode=" + result.metadata.versionCode
                    + " minSdk=" + result.metadata.minSdk
                    + " requestedVersion=" + request.versionOrAny()
                    + " requestedCodes=" + java.util.Arrays.toString(
                    request.validationCodes())
                    + " size=" + typed.length()
                    + " md5=" + HelperFiles.md5(typed)
                    + " sha1=" + HelperFiles.sha1(typed)
                    + " sha256=" + sha256);
            ApkSignatureInspector.SignatureInfo signature =
                    ApkSignatureInspector.inspect(typed);
            HelperFiles.log("APK signature from " + host + ": "
                    + signature.summary());
        } catch (IOException error) {
            HelperFiles.log("Rejected " + type + " from " + host + " ("
                    + error.getClass().getSimpleName() + "): " + error.getMessage()
                    + " size=" + typed.length());
            //noinspection ResultOfMethodCallIgnored
            typed.delete();
            throw error;
        }
        return new Staged(typed, type, host);
    }

    File newBrowserDownloadDir(String label) {
        return new File(stagingDir, "browser-" + label + "-"
                + candidateCounter.incrementAndGet());
    }

    private static boolean isBrowserProtectedHost(String host) {
        return Http.isHost(host, "apkmirror.com")
                || Http.isHost(host, "apkpure.com")
                || Http.isHost(host, "uptodown.com")
                || Http.isHost(host, "apkcube.com");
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
        if (settings.cacheEnabled && !staged.fromCache) {
            CacheStore.store(staged.file, request, staged.sourceHost);
        }
        HelperFiles.log("Delivering archiveType=" + staged.archiveType
                + " fromCache=" + staged.fromCache
                + " source=" + staged.sourceHost
                + " size=" + staged.file.length());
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
        String last = failures.get(failures.size() - 1);
        return "Could not download " + request.packageName
                + (request.versionName == null ? "" : " " + request.versionName)
                + ". " + last;
    }

    void cleanup() {
        if (browser != null) {
            browser.close();
            browser = null;
        }
        http.clearBrowser();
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
