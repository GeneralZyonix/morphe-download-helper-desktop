package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;

/** Uptodown mobile API source with a visible-browser Turnstile fallback. */
final class UptodownResolver {

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final HelperOutput output;
    private final BrowserSession browser;

    UptodownResolver(DownloadOrchestrator orchestrator, HelperRequest request,
                     HelperOutput output, BrowserSession browser) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.output = output;
        this.browser = browser;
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
        if (isValidationFailure(plainError)) {
            throw plainError;
        }
        if (request.allowSplitArchive) {
            try {
                return downloadForKind(version, "xapk");
            } catch (IOException splitError) {
                if (isValidationFailure(splitError)) {
                    throw splitError;
                }
                if (canUseBrowserFallback(plainError)
                        && canUseBrowserFallback(splitError)) {
                    return requireBrowser();
                }
                throw new IOException("Uptodown APK failed: "
                        + message(plainError) + "; XAPK failed: " + message(splitError));
            }
        }
        if (canUseBrowserFallback(plainError)) {
            return requireBrowser();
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

    private DownloadOrchestrator.Staged requireBrowser() throws IOException {
        if (browser == null) {
            throw new IOException("Uptodown requires browser verification");
        }
        return resolveWithBrowser();
    }

    /** Opens the Uptodown download page and lets the user solve Turnstile. */
    DownloadOrchestrator.Staged resolveWithBrowser() throws IOException {
        if (browser == null) {
            throw new IOException("Uptodown requires browser verification");
        }
        String version = request.versionName == null ? "" : request.versionName;
        String kind = request.prefersSplitArchive() ? "xapk" : "apk";
        UptodownApi.App app = UptodownApi.resolve(request.packageName);
        UptodownApi.Release release = null;
        try {
            release = UptodownApi.findRelease(app, version, kind);
        } catch (Exception ignored) {
        }
        if (release == null && request.isVersionNameRequested()
                && !UptodownApi.canUseWebFallback(version, app.lastVersion)) {
            throw new IOException("Requested version " + version
                    + " is not the Uptodown web build"
                    + (app.lastVersion == null || app.lastVersion.isEmpty()
                    ? "" : " (latest is " + app.lastVersion + ")"));
        }
        String page = app.slug.endsWith("/") ? app.slug : app.slug + "/";
        String url = page + (release == null ? "descargar" : "descargar/" + release.fileId);
        output.progress(null, null,
                "Complete the Uptodown check in the browser window");
        browser.fetchHtml(url);
        output.progress(null, null,
                "Click the green Download button in the browser window");
        File downloadDir = orchestrator.newBrowserDownloadDir("uptodown");
        File downloaded = browser.triggerPageDownload(downloadDir,
                uptodownPageScript(),
                (done, total) -> output.progress(done,
                        total > 0 ? total : null, "Downloading from uptodown.com"));
        return orchestrator.stageLocalFile(downloaded, "uptodown.com");
    }

    private static boolean isValidationFailure(IOException error) {
        if (error == null) {
            return false;
        }
        String message = error.getMessage();
        return message != null && (message.startsWith("Downloaded ")
                || message.startsWith("Uptodown SHA-256 mismatch"));
    }

    private static boolean canUseBrowserFallback(IOException error) {
        if (error == null) {
            return false;
        }
        // A file that downloaded fine but mismatched the request would be the
        // same build on the web page, so skip a pointless Turnstile round.
        return !isValidationFailure(error);
    }

    /** Dismisses cookie banners and tries the page download button if ready. */
    private static String uptodownPageScript() {
        return "(function(){"
                + "function clickReject(doc){try{"
                + "var els=doc.querySelectorAll('button,a,[role=button],[role=link]');"
                + "for(var i=0;i<els.length;i++){var e=els[i];"
                + "var t=(e.innerText||e.textContent||'').replace(/\\s+/g,' ').trim().toLowerCase();"
                + "if(!t||t.length>40)continue;"
                + "if(t==='reject all'||t==='reject'||t==='decline'||t==='refuse'"
                + "||t==='only necessary'||t==='necessary only'"
                + "||t.indexOf('reject all')>=0||t.indexOf('only necessary')>=0){"
                + "e.click();return true;}}"
                + "var fs=doc.querySelectorAll('iframe');"
                + "for(var j=0;j<fs.length;j++){try{if(fs[j].contentDocument"
                + "&&clickReject(fs[j].contentDocument))return true;}catch(err){}}"
                + "}catch(err){}return false;}"
                + "var n=0;var clicked=false;"
                + "var t=setInterval(function(){n++;"
                + "clickReject(document);"
                + "if(!clicked&&n>=4){var b=document.getElementById('detail-download-button');"
                + "if(b){clicked=true;try{b.click();}catch(e){}}}"
                + "if(n>360)clearInterval(t);},500);})();";
    }

    private static String message(Throwable error) {
        if (error == null) {
            return "not tried";
        }
        String text = error.getMessage();
        return text == null || text.isEmpty() ? error.getClass().getSimpleName() : text;
    }
}
