package be.alterra.morphehelper.desktop;

import java.io.IOException;

/** Uptodown mobile API source (headless; no Turnstile web fallback). */
final class UptodownResolver {

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;

    UptodownResolver(DownloadOrchestrator orchestrator, HelperRequest request) {
        this.orchestrator = orchestrator;
        this.request = request;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        String version = request.versionName == null ? "" : request.versionName;
        if (request.prefersSplitArchive()) {
            return downloadForKind(version, "xapk");
        }
        IOException plainError;
        try {
            return downloadForKind(version, "apk");
        } catch (IOException error) {
            plainError = error;
        }
        if (request.allowSplitArchive) {
            try {
                return downloadForKind(version, "xapk");
            } catch (IOException splitError) {
                throw new IOException("Uptodown APK failed: " + message(plainError)
                        + "; XAPK failed: " + message(splitError));
            }
        }
        throw plainError;
    }

    private DownloadOrchestrator.Staged downloadForKind(String version, String kind)
            throws IOException {
        UptodownApi.Prepared prepared = UptodownApi.prepare(
                request.packageName, version, kind);
        DownloadOrchestrator.Staged staged = orchestrator.stageFromUrl(
                prepared.download.url, "https://www.uptodown.com/", "Uptodown");
        if (prepared.download.sha256 != null && !prepared.download.sha256.isEmpty()
                && !UptodownApi.verifySha256(staged.file, prepared.download.sha256)) {
            //noinspection ResultOfMethodCallIgnored
            staged.file.delete();
            throw new IOException("Uptodown SHA-256 mismatch");
        }
        return staged;
    }

    private static String message(Throwable error) {
        if (error == null) {
            return "not tried";
        }
        String text = error.getMessage();
        return text == null || text.isEmpty() ? error.getClass().getSimpleName() : text;
    }
}
