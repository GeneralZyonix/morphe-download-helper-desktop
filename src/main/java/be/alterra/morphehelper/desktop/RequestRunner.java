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
                + " split=" + request.allowSplitArchive);
        HelperSettings settings = HelperSettings.load();
        Http http = new Http();
        http.configureDownloads(settings.multiConnectionDownloads,
                settings.maxConnections);
        DownloadOrchestrator orchestrator = new DownloadOrchestrator(
                request, output, requestDir, http, settings);
        try {
            DownloadOrchestrator.Staged staged = orchestrator.resolve();
            File delivered = orchestrator.deliver(staged);
            output.result(null, staged.sourceHost);
            HelperFiles.log("Delivered " + delivered.getAbsolutePath());
            return EXIT_OK;
        } catch (Exception error) {
            HelperFiles.log("Download failed", error);
            writeFailure(output, error.getMessage());
            return EXIT_FAILED;
        } finally {
            orchestrator.cleanup();
        }
    }

    private static void writeFailure(HelperOutput output, String message) {
        try {
            output.result(message == null || message.trim().isEmpty()
                    ? "Download failed" : message, null);
        } catch (Exception ignored) {
        }
    }
}
