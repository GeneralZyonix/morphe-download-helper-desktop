package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * APKCube source. APKCube's catalogue page is server rendered, but its final
 * download button is a client-side action (and may ask for a human check), so
 * the download step uses the shared browser session.
 */
final class ApkCubeResolver {

    private static final String BASE = "https://apkcube.com";

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;
    private final HelperOutput output;
    private final BrowserSession browser;

    ApkCubeResolver(DownloadOrchestrator orchestrator, HelperRequest request,
                    Http http, HelperOutput output, BrowserSession browser) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
        this.output = output;
        this.browser = browser;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        if (browser == null) {
            String url = downloaderUrl();
            output.progress(null, null, "Searching APKCube");
            String html = http.getText(url, null);
            if (findDownloadPage(html, request.packageName) == null) {
                throw new IOException("No matching app on APKCube");
            }
            // The final download button is a React action which needs the
            // browser session; let the orchestrator retry this source there.
            throw new IOException("APKCube download needs browser verification");
        }
        return resolveWithBrowser();
    }

    DownloadOrchestrator.Staged resolveWithBrowser() throws IOException {
        if (browser == null) {
            throw new IOException("APKCube requires the browser session");
        }
        browser.setNavigationGuard("apkcube.com", "apkcf.com",
                "cloudflarestorage.com", "r2.dev", "challenges.cloudflare.com");
        try {
            output.progress(null, null, "Searching APKCube");
            String html = browser.fetchHtml(downloaderUrl());
            String pagePath = findDownloadPage(html, request.packageName);
            if (pagePath == null) {
                throw new IOException("No matching app on APKCube");
            }
            String downloadUrl = pagePath.startsWith("http")
                    ? pagePath : BASE + (pagePath.startsWith("/") ? pagePath : "/" + pagePath);
            if (request.isVersionNameRequested()
                    && !downloadUrl.contains("version=")
                    && !downloadUrl.contains("?")) {
                downloadUrl += "?version=" + URLEncoder.encode(
                        request.versionName, StandardCharsets.UTF_8.name());
            }
            output.progress(null, null, "Opening APKCube download page");
            browser.fetchHtml(downloadUrl);
            output.progress(null, null,
                    "Preparing APKCube download in the browser window");
            File downloadDir = orchestrator.newBrowserDownloadDir("apkcube");
            File downloaded = browser.triggerPageDownload(downloadDir,
                    this::clickAndVerify, (done, total) -> output.progress(done,
                            total > 0 ? total : null, "Downloading from APKCube"));
            return orchestrator.stageLocalFile(downloaded, "apkcube.com");
        } finally {
            try {
                browser.setNavigationGuard();
            } catch (Exception ignored) {
            }
        }
    }

    private String downloaderUrl() throws IOException {
        return BASE + "/apk-downloader?url="
                + URLEncoder.encode(request.packageName, StandardCharsets.UTF_8.name());
    }

    static String findDownloadPage(String html, String packageName) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        // Normal HTML/JSON anchors after unescaping Next.js flight data.
        String normalized = html.replace("\\\"", "\"").replace("\\/", "/");
        Pattern pattern = Pattern.compile(
                "(?:href\\s*=\\s*\"|\"href\"\\s*:\\s*\")([^\"]*?/download(?:\\?[^\"]*)?)",
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(normalized);
        String first = null;
        while (matcher.find()) {
            String link = Http.decodeHtml(matcher.group(1));
            if (link.contains("apk-downloader")) {
                continue;
            }
            if (first == null) {
                first = link;
            }
            if (packageName != null
                    && link.toLowerCase().contains("/" + packageName.toLowerCase() + "/")) {
                return link;
            }
        }
        return first;
    }

    private void clickAndVerify(BrowserSession session) throws IOException {
        dismissConsent(session);
        String clickInfo = findDownloadButton(session);
        if (clickInfo == null) {
            throw new IOException("APKCube download button not found");
        }
        org.json.JSONObject click = new org.json.JSONObject(clickInfo);
        HelperFiles.log("APKCube trusted download click at "
                + click.optDouble("x") + "," + click.optDouble("y"));
        session.setNavigationGuard();
        session.clickAt(click.getDouble("x"), click.getDouble("y"));
        if (!waitForHoldButton(session)) {
            HelperFiles.log("APKCube verification hold button did not appear; "
                    + "waiting for direct download");
            return;
        }
        for (int attempt = 1; attempt <= 3; attempt++) {
            String holdInfo = findHoldButton(session);
            if (holdInfo == null) {
                break;
            }
            org.json.JSONObject hold = new org.json.JSONObject(holdInfo);
            double hx = hold.getDouble("x");
            double hy = hold.getDouble("y");
            HelperFiles.log("APKCube verification hold button at " + hx + "," + hy
                    + " (attempt " + attempt + ")");
            session.pressAndHoldUntil(hx, hy, 8000L, () -> {
                try {
                    String width = session.evaluate(holdProgressExpression());
                    if (width == null || width.isEmpty()) {
                        return false;
                    }
                    width = width.trim();
                    if (width.endsWith("%")) {
                        width = width.substring(0, width.length() - 1).trim();
                    }
                    return Double.parseDouble(width) >= 99.95;
                } catch (Exception ignored) {
                    return false;
                }
            });
            sleepQuietly(300);
            String state = session.evaluate(holdStatusExpression());
            boolean stillWaiting = session.evaluate("(function(){"
                    + "var d=document.querySelector('[role=dialog]');"
                    + "if(!d)return 'done';"
                    + "var bs=d.querySelectorAll('button');"
                    + "for(var i=0;i<bs.length;i++){"
                    + "var b=bs[i];"
                    + "if(b.querySelector('span[aria-hidden=\"true\"]')){"
                    + "var r=b.getBoundingClientRect();"
                    + "if(r.width>0&&r.height>0)return 'waiting';}}"
                    + "return 'done';})()").equals("waiting");
            HelperFiles.log("APKCube verification result: " + state);
            if (!stillWaiting) {
                long tokenDeadline = System.currentTimeMillis() + 30_000L;
                boolean progressShown = false;
                while (System.currentTimeMillis() < tokenDeadline) {
                    sleepQuietly(500);
                    String tokenInfo = session.evaluate("(function(){"
                            + "var cf=document.querySelector('#cf-turnstile');"
                            + "if(!cf)return 'no-turnstile';"
                            + "var t=document.querySelector('input[name=cf-turnstile-response]');"
                            + "return 'turnstile token=' + (t?t.value.length:0);})()");
                    if (tokenInfo != null && tokenInfo.startsWith("no-turnstile")) {
                        String dialogText = session.evaluate("(function(){"
                                + "var d=document.querySelector('[role=dialog]');"
                                + "return (d?d.innerText:document.body?document.body.innerText:'')"
                                + ".replace(/\\s+/g,' ').slice(0,300);})()");
                        String pageText = dialogText == null ? "" : dialogText;
                        HelperFiles.log("APKCube verification widget disappeared; page="
                                + pageText);
                        if (pageText.matches("(?is).*(fout|probeer opnieuw|try again"
                                + "|retry|verificatie kon niet|verification failed"
                                + "|error 600|\\berror\\b).*")) {
                            throw new IOException("APKCube verification could not be loaded");
                        }
                        waitForPostVerification(session);
                        clickBundleDownload(session);
                        return;
                    }
                    if (tokenInfo != null && !tokenInfo.contains("token=0")) {
                        HelperFiles.log("APKCube " + tokenInfo);
                        waitForPostVerification(session);
                        clickBundleDownload(session);
                        return;
                    }
                    String errorState = session.evaluate("(function(){"
                            + "var d=document.querySelector('[role=dialog]');"
                            + "var t=d?(d.innerText||''):'';"
                            + "if(/fout|probeer opnieuw|try again|retry|error/i.test(t)){"
                            + "return 'error';}return '';})()");
                    if ("error".equals(errorState)) {
                        HelperFiles.log("APKCube verification failed with a page error");
                        throw new IOException("APKCube verification failed (Cloudflare/Turnstile error)");
                    }
                    if (!progressShown) {
                        progressShown = true;
                        HelperFiles.log("APKCube " + (tokenInfo == null
                                ? "turnstile pending" : tokenInfo));
                        output.progress(null, null,
                                "Waiting for APKCube verification to finish");
                    }
                }
                HelperFiles.log("APKCube Turnstile was not completed in time");
                throw new IOException("APKCube Turnstile verification timed out");
            }
            sleepQuietly(500);
        }
        throw new IOException("APKCube hold verification was not accepted");
    }

    private void waitForPostVerification(BrowserSession session) throws IOException {
        long deadline = System.currentTimeMillis() + 8_000L;
        while (System.currentTimeMillis() < deadline) {
            sleepQuietly(250);
            String state = session.evaluate("(function(){"
                    + "var d=document.querySelector('[role=dialog]');"
                    + "var text=d?(d.innerText||''):(document.body?document.body.innerText:'');"
                    + "return text.replace(/\\s+/g,' ').slice(0,280);})()");
            if (state == null) {
                continue;
            }
            String lower = state.toLowerCase(java.util.Locale.US);
            if (lower.matches("(?s).*(mislukt|probeer|opnieuw|ging iets mis|verlopen"
                    + "|te veel|niet meer beschikbaar|kon niet worden geladen"
                    + "|failed|error|try again|expired|too many|unavailable"
                    + "|rate limit|captcha).*")) {
                HelperFiles.log("APKCube verification was rejected: " + state);
                throw new IOException("APKCube verification was rejected: " + state);
            }
            if (lower.contains("voorbereid") || lower.contains("preparing")
                    || lower.contains("download is gestart") || lower.contains("download started")) {
                HelperFiles.log("APKCube page accepted verification: " + state);
                return;
            }
            String bundleDialog = session.evaluate("document.querySelector("
                    + "'[role=dialog] input[name=bundle-files-mode]') ? 'ready' : ''");
            if ("ready".equals(bundleDialog)) {
                HelperFiles.log("APKCube bundle dialog is ready");
                return;
            }
        }
    }

    private boolean clickBundleDownload(BrowserSession session) throws IOException {
        for (int attempt = 0; attempt < 48; attempt++) {
            String info = session.evaluate("(function(){"
                    + "var d=document.querySelector('[role=dialog]');"
                    + "if(!d)return '';"
                    + "var bs=d.querySelectorAll('button');"
                    + "for(var i=0;i<bs.length;i++){"
                    + "var tx=((bs[i].textContent||'')+' '+(bs[i].getAttribute('aria-label')||''))"
                    + ".replace(/\\s+/g,' ').trim().toLowerCase();"
                    + "if(tx.indexOf('sluiten')>=0||tx.indexOf('close')>=0)continue;"
                    + "var isPkg=tx.indexOf('apks')>=0||tx.indexOf('xapk')>=0||tx.indexOf('apk')>=0;"
                    + "var isDownload=tx.indexOf('download')>=0||tx.indexOf('descargar')>=0"
                    + "||tx.indexOf('telecharger')>=0||tx.indexOf('t\\u00e9l\\u00e9charger')>=0"
                    + "||tx.indexOf('herunterladen')>=0||tx.indexOf('indir')>=0;"
                    + "if(!isPkg||!isDownload)continue;"
                    + "var r=bs[i].getBoundingClientRect();"
                    + "if(r.width<=0||r.height<=0)continue;"
                    + "if(r.top<0||r.bottom>window.innerHeight){"
                    + "window.scrollTo({top:Math.max(0,window.scrollY+r.top-250),behavior:'instant'});"
                    + "return '';}"
                    + "return JSON.stringify({x:r.left+r.width/2,y:r.top+r.height/2,"
                    + "text:tx.slice(0,80)});}"
                    + "return '';})()");
            if (info != null && !info.isEmpty()) {
                org.json.JSONObject click = new org.json.JSONObject(info);
                HelperFiles.log("APKCube bundle download click at "
                        + click.optDouble("x") + "," + click.optDouble("y")
                        + " (" + click.optString("text") + ")");
                session.clickAt(click.getDouble("x"), click.getDouble("y"));
                sleepQuietly(600);
                return true;
            }
            sleepQuietly(250);
        }
        HelperFiles.log("APKCube bundle download button was not found");
        return false;
    }

    private void dismissConsent(BrowserSession session) throws IOException {
        long deadline = System.currentTimeMillis() + 4000L;
        boolean clicked = false;
        while (System.currentTimeMillis() < deadline) {
            String result = session.evaluate("(function(){"
                    + "var e=document.querySelector('.fc-cta-consent');"
                    + "if(e&&e.offsetParent!==null){e.click();return 'ok';}"
                    + "return e?'hidden':'wait';})()");
            if ("ok".equals(result)) {
                clicked = true;
                break;
            }
            sleepQuietly(250);
        }
        if (clicked) {
            HelperFiles.log("APKCube consent dismissed");
            sleepQuietly(600);
        }
    }

    private String findDownloadButton(BrowserSession session) throws IOException {
        for (int attempt = 0; attempt < 12; attempt++) {
            String info = session.evaluate("(function(){"
                    + "var bs=document.querySelectorAll('button');"
                    + "for(var i=0;i<bs.length;i++){"
                    + "var r=bs[i].getBoundingClientRect();"
                    + "if(r.width<=0||r.height<=0||r.height>120)continue;"
                    + "var tx=((bs[i].textContent||'')+' '+(bs[i].getAttribute('aria-label')||'')).replace(/\\s+/g,' ').trim().toLowerCase();"
                    + "if(tx.indexOf('install')>=0||tx.indexOf('normaal')>=0||tx.indexOf('normal')>=0"
                    + "||tx.indexOf('geavanceerd')>=0||tx.indexOf('advanced')>=0)continue;"
                    + "var isPackage=tx.indexOf('apks')>=0||tx.indexOf('xapk')>=0||tx.indexOf('apk')>=0;"
                    + "var isDownload=tx.indexOf('download')>=0||tx.indexOf('descargar')>=0"
                    + "||tx.indexOf('telecharger')>=0||tx.indexOf('t\\u00e9l\\u00e9charger')>=0"
                    + "||tx.indexOf('herunterladen')>=0||tx.indexOf('indir')>=0;"
                    + "if(!isPackage||!isDownload)continue;"
                    + "window.scrollTo({top:Math.max(0,window.scrollY+r.top-250),behavior:'instant'});"
                    + "return 'found';}"
                    + "return '';})()");
            if (!"found".equals(info)) {
                sleepQuietly(250);
                continue;
            }
            sleepQuietly(250);
            String rect = session.evaluate("(function(){"
                    + "var bs=document.querySelectorAll('button');"
                    + "for(var i=0;i<bs.length;i++){"
                    + "var r=bs[i].getBoundingClientRect();"
                    + "if(r.width<=0||r.height<=0||r.height>120)continue;"
                    + "if(r.top<0||r.bottom>window.innerHeight)continue;"
                    + "var tx=((bs[i].textContent||'')+' '+(bs[i].getAttribute('aria-label')||'')).replace(/\\s+/g,' ').trim().toLowerCase();"
                    + "if(tx.indexOf('install')>=0||tx.indexOf('normaal')>=0||tx.indexOf('normal')>=0"
                    + "||tx.indexOf('geavanceerd')>=0||tx.indexOf('advanced')>=0)continue;"
                    + "var isPackage=tx.indexOf('apks')>=0||tx.indexOf('xapk')>=0||tx.indexOf('apk')>=0;"
                    + "var isDownload=tx.indexOf('download')>=0||tx.indexOf('descargar')>=0"
                    + "||tx.indexOf('telecharger')>=0||tx.indexOf('t\\u00e9l\\u00e9charger')>=0"
                    + "||tx.indexOf('herunterladen')>=0||tx.indexOf('indir')>=0;"
                    + "if(!isPackage||!isDownload)continue;"
                    + "return JSON.stringify({x:r.left+r.width/2,y:r.top+r.height/2});}"
                    + "return '';})()");
            if (rect != null && !rect.isEmpty()) {
                return rect;
            }
            sleepQuietly(200);
        }
        return null;
    }

    private boolean waitForHoldButton(BrowserSession session) throws IOException {
        for (int attempt = 0; attempt < 24; attempt++) {
            String rect = findHoldButton(session);
            if (rect != null) {
                return true;
            }
            sleepQuietly(200);
        }
        return false;
    }

    private String findHoldButton(BrowserSession session) throws IOException {
        String rect = null;
        for (int attempt = 0; attempt < 8; attempt++) {
            rect = session.evaluate("(function(){"
                    + "var d=document.querySelector('[role=dialog]')||document;"
                    + "var bs=d.querySelectorAll('button');"
                    + "for(var i=0;i<bs.length;i++){"
                    + "var b=bs[i];"
                    + "var span=b.querySelector('span[aria-hidden=\"true\"]');"
                    + "var circles=b.querySelectorAll('svg circle[stroke-dashoffset]');"
                    + "if(!span&&circles.length===0)continue;"
                    + "var r=b.getBoundingClientRect();"
                    + "if(r.width<=0||r.height<=0)continue;"
                    + "window.scrollTo({top:Math.max(0,window.scrollY+r.top-250),behavior:'instant'});"
                    + "return 'found';}"
                    + "return '';})()");
            if ("found".equals(rect)) {
                break;
            }
            sleepQuietly(150);
        }
        if (!"found".equals(rect)) {
            return null;
        }
        sleepQuietly(200);
        String info = session.evaluate("(function(){"
                + "var d=document.querySelector('[role=dialog]')||document;"
                + "var bs=d.querySelectorAll('button');"
                + "for(var i=0;i<bs.length;i++){"
                + "var b=bs[i];"
                + "var span=b.querySelector('span[aria-hidden=\"true\"]');"
                + "var circles=b.querySelectorAll('svg circle[stroke-dashoffset]');"
                + "if(!span&&circles.length===0)continue;"
                + "var r=b.getBoundingClientRect();"
                + "if(r.width<=0||r.height<=0)continue;"
                + "if(r.top<0||r.bottom>window.innerHeight){"
                + "window.scrollTo({top:Math.max(0,window.scrollY+r.top-250),behavior:'instant'});"
                + "return '';}"
                + "return JSON.stringify({x:r.left+r.width/2,y:r.top+r.height/2});}"
                + "return '';})()");
        if (info == null || info.isEmpty()) {
            sleepQuietly(200);
            info = session.evaluate("(function(){"
                    + "var d=document.querySelector('[role=dialog]')||document;"
                    + "var bs=d.querySelectorAll('button');"
                    + "for(var i=0;i<bs.length;i++){"
                    + "var b=bs[i];"
                    + "var span=b.querySelector('span[aria-hidden=\"true\"]');"
                    + "var circles=b.querySelectorAll('svg circle[stroke-dashoffset]');"
                    + "if(!span&&circles.length===0)continue;"
                    + "var r=b.getBoundingClientRect();"
                    + "if(r.width<=0||r.height<=0)continue;"
                    + "return JSON.stringify({x:r.left+r.width/2,y:r.top+r.height/2});}"
                    + "return '';})()");
        }
        return info == null || info.isEmpty() ? null : info;
    }

    private static String holdProgressExpression() {
        return "(function(){"
                + "var d=document.querySelector('[role=dialog]');"
                + "if(!d)return '';"
                + "var b=d.querySelector('button span[aria-hidden=\"true\"]');"
                + "return b&&b.style?(b.style.width||''):'';})()";
    }

    private static String holdStatusExpression() {
        return "(function(){"
                + "var d=document.querySelector('[role=dialog]');"
                + "if(!d)return 'dialog-closed';"
                + "return (d.innerText||'').replace(/\\s+/g,' ').slice(0,220);})()";
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
