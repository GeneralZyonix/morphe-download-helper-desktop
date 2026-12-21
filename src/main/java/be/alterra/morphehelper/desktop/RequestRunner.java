package be.alterra.morphehelper.desktop;

import java.io.File;

/** Executes one {@code --morphe-request <request.json>} run. */
final class RequestRunner {

    static final int EXIT_OK = 0;
    static final int EXIT_FAILED = 1;
    static final int EXIT_CANCELLED = 2;

    int run(File requestFile) {
        if (requestFile == null || !requestFile.isFile()) {
            HelperFiles.log("Request file does not exist: " + requestFile);
            return EXIT_FAILED;
        }
        File absolute = requestFile.getAbsoluteFile();
        File requestDir = absolute.getParentFile();
        HelperOutput output = new HelperOutput(requestDir);
        long requestStarted = System.currentTimeMillis();
        HelperFiles.log("===== Helper request start =====");
        HelperFiles.log("Helper version=" + BuildInfo.version()
                + " protocol=1 java=" + System.getProperty("java.version")
                + " vendor=" + System.getProperty("java.vendor")
                + " os=" + System.getProperty("os.name") + " "
                + System.getProperty("os.version") + " arch="
                + System.getProperty("os.arch")
                + " locale=" + java.util.Locale.getDefault()
                + " timezone=" + java.util.TimeZone.getDefault().getID()
                + " cpus=" + Runtime.getRuntime().availableProcessors()
                + " maxMemoryMb=" + (Runtime.getRuntime().maxMemory() / (1024 * 1024)));
        HelperFiles.log("Data dir=" + HelperPaths.dataDir().getAbsolutePath()
                + " request file=" + absolute.getAbsolutePath());
        HelperRequest request;
        try {
            request = HelperRequest.load(absolute);
        } catch (Exception error) {
            HelperFiles.log("Could not read request", error);
            writeFailure(output, error.getMessage());
            return EXIT_FAILED;
        }
        HelperFiles.log("Request " + request.requestId + " for "
                + request.packageName + " " + request.versionOrAny()
                + " appName=" + request.appName
                + " versionCodes=" + java.util.Arrays.toString(request.versionCodes)
                + " deviceVersionCode=" + request.deviceVersionCode
                + " minSdk=" + request.minSdk
                + " compatibleVersions=" + java.util.Arrays.toString(
                request.compatibleVersionNames)
                + " abis=" + java.util.Arrays.toString(request.supportedAbis)
                + " formFactor=" + request.formFactor
                + " fileType=" + request.fileType
                + " split=" + request.allowSplitArchive
                + " stockInstallRequired=" + request.stockInstallRequired
                + " caller=" + request.callerName + " " + request.callerVersion
                + " webSearchUrl=" + request.webSearchUrl
                + " fallbackWebUrl=" + request.fallbackWebUrl
                + " outputDir=" + request.outputDir.getAbsolutePath());
        HelperSettings settings = HelperSettings.load();
        HelperFiles.log("Settings: enabledSources=" + settings.enabledSources()
                + " sourceOrder=" + settings.sourceOrder
                + " disabled=" + settings.disabledSources
                + " multiConnection=" + settings.multiConnectionDownloads
                + " maxConnections=" + settings.maxConnections
                + " browserVerification=" + settings.browserVerification
                + " cacheEnabled=" + settings.cacheEnabled
                + " cacheMaxAgeDays=" + settings.cacheMaxAgeDays
                + " cacheMaxSizeMb=" + settings.cacheMaxSizeMb
                + " theme=" + settings.themeMode + "/" + settings.themeAccent
                + " uiLanguage=" + settings.uiLanguage
                + " virusTotalEnabled=" + settings.virusTotalEnabled
                + " virusTotalKeyConfigured=" + settings.hasVirusTotalKey()
                + " virusTotalUploadUnknown=" + settings.virusTotalUploadUnknown
                + " manualLinks=" + settings.manualLinks.size()
                + " githubTokenConfigured=" + settings.hasGithubToken()
                + " githubPinnedRepos=" + settings.githubPinnedRepos);
        CacheStore.Stats beforeCache = CacheStore.stats();
        HelperFiles.log("Cache before request: files=" + beforeCache.files
                + " bytes=" + beforeCache.bytes);
        Http http = new Http();
        http.configureDownloads(settings.multiConnectionDownloads,
                settings.maxConnections);
        java.util.List<HelperRequest> attempts = new java.util.ArrayList<>();
        attempts.add(request);
        if (request.isVersionNameRequested()) {
            int added = 0;
            for (String compatible : request.compatibleVersionNames) {
                if (compatible == null || compatible.trim().isEmpty()
                        || ApkValidator.sameVersion(compatible, request.versionName)
                        || added >= 6) {
                    continue;
                }
                attempts.add(request.withVersionFallback(compatible.trim()));
                added++;
            }
        }
        Exception lastError = null;
        for (int i = 0; i < attempts.size(); i++) {
            HelperRequest attempt = attempts.get(i);
            long attemptStarted = System.currentTimeMillis();
            if (i > 0) {
                HelperFiles.log("Exact version unavailable; trying compatible version "
                        + attempt.versionName);
                output.progress(null, null, "Trying compatible version "
                        + attempt.versionName);
            }
            DownloadOrchestrator orchestrator = new DownloadOrchestrator(
                    attempt, output, requestDir, http, settings);
            try {
                DownloadOrchestrator.Staged staged = orchestrator.resolve();
                File delivered = orchestrator.deliver(staged);
                if (settings.virusTotalEnabled) {
                    output.progress(null, null, "Checking VirusTotal");
                    try {
                        VirusTotalChecker.Result scan =
                                new VirusTotalChecker().check(delivered, settings);
                        HelperFiles.log("VirusTotal result: " + scan.logSummary());
                        String scanMessage = scan.progressMessage();
                        if (scanMessage != null && !scanMessage.isEmpty()) {
                            output.progress(null, null, scanMessage);
                        }
                    } catch (Exception scanError) {
                        HelperFiles.log("VirusTotal check failed without blocking delivery",
                                scanError);
                    }
                }
                output.result(null, staged.sourceHost);
                long elapsed = System.currentTimeMillis() - attemptStarted;
                HelperFiles.log("Delivered " + delivered.getAbsolutePath()
                        + " source=" + staged.sourceHost
                        + " cache=" + staged.fromCache
                        + " archiveType=" + staged.archiveType
                        + " size=" + delivered.length()
                        + " md5=" + HelperFiles.md5(delivered)
                        + " sha1=" + HelperFiles.sha1(delivered)
                        + " sha256=" + HelperFiles.sha256(delivered)
                        + " attemptMs=" + elapsed
                        + " totalMs=" + (System.currentTimeMillis() - requestStarted));
                return EXIT_OK;
            } catch (Exception error) {
                lastError = error;
                HelperFiles.log("Attempt " + attempt.versionOrAny() + " failed after "
                        + (System.currentTimeMillis() - attemptStarted) + " ms",
                        error);
            } finally {
                orchestrator.cleanup();
            }
        }
        HelperFiles.log("===== Helper request failed totalMs="
                + (System.currentTimeMillis() - requestStarted) + " =====");
        writeFailure(output, lastError == null ? "Download failed"
                : lastError.getMessage());
        return EXIT_FAILED;
    }

    private static void writeFailure(HelperOutput output, String message) {
        try {
            output.result(message == null || message.trim().isEmpty()
                    ? "Download failed" : message, null);
        } catch (Exception ignored) {
        }
    }
}
