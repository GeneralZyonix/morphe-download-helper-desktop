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
        browser.setMobileEmulation(true);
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
                    "Confirming APKCube download in the browser window");
            File downloadDir = orchestrator.newBrowserDownloadDir("apkcube");
            File downloaded = browser.triggerPageDownload(downloadDir, triggerScript(),
                    (done, total) -> output.progress(done,
                            total > 0 ? total : null, "Downloading from APKCube"));
            return orchestrator.stageLocalFile(downloaded, "apkcube.com");
        } finally {
            try {
                browser.setMobileEmulation(false);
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

    private String triggerScript() {
        return "(function(){"
                + "var mainClicked=false;"
                + "function clickDownload(root){"
                + "var buttons=root.querySelectorAll('button');"
                + "for(var j=0;j<buttons.length;j++){"
                + "var button=buttons[j];"
                + "var label=((button.textContent||'')+' '+(button.getAttribute('aria-label')||'')).toLowerCase();"
                + "if(label.indexOf('install')>=0)continue;"
                + "if(label.indexOf('normaal')>=0||label.indexOf('normal')>=0"
                + "||label.indexOf('geavanceerd')>=0||label.indexOf('advanced')>=0)continue;"
                + "var isPackage=label.indexOf('apks')>=0||label.indexOf('xapk')>=0||label.indexOf('apk')>=0;"
                + "var isDownload=label.indexOf('download')>=0||label.indexOf('descargar')>=0"
                + "||label.indexOf('telecharger')>=0||label.indexOf('t\u00e9l\u00e9charger')>=0"
                + "||label.indexOf('herunterladen')>=0||label.indexOf('indir')>=0;"
                + "if(!isPackage||!isDownload)continue;"
                + "var names=Object.getOwnPropertyNames(button);"
                + "for(var k=0;k<names.length;k++){"
                + "if(names[k].indexOf('__reactProps')===0){"
                + "var props=button[names[k]];"
                + "if(props&&typeof props.onClick==='function'){"
                + "props.onClick.call(button,{currentTarget:button,target:button,"
                + "preventDefault:function(){},stopPropagation:function(){},nativeEvent:{}});"
                + "return true;}}}"
                + "button.click();return true;}"
                + "return false;}"
                + "var tries=0;"
                + "var timer=setInterval(function(){"
                + "tries++;if(tries>480){clearInterval(timer);return;}"
                + "var dialogs=document.querySelectorAll('[role=dialog]');"
                + "for(var d=0;d<dialogs.length;d++){"
                + "var text=(dialogs[d].innerText||'').toLowerCase();"
                + "if(text.indexOf('bundle')<0&&text.indexOf('bundel')<0&&text.indexOf('paquete')<0)continue;"
                + "if(clickDownload(dialogs[d])){clearInterval(timer);return;}}"
                + "if(!mainClicked&&clickDownload(document)){mainClicked=true;}"
                + "},500);})();";
    }
}
