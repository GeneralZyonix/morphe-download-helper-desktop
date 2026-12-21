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
                + " fileType=" + request.fileType
                + " split=" + request.allowSplitArchive
                + " formFactor=" + request.formFactor);
        HelperSettings settings = HelperSettings.load();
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
                output.result(null, staged.sourceHost);
                HelperFiles.log("Delivered " + delivered.getAbsolutePath());
                return EXIT_OK;
            } catch (Exception error) {
                lastError = error;
                HelperFiles.log("Attempt " + attempt.versionOrAny() + " failed",
                        error);
            } finally {
                orchestrator.cleanup();
            }
        }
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
