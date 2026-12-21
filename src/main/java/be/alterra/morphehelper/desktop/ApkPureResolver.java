package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** APKPure direct API source with a visible-browser page fallback. */
final class ApkPureResolver {

    private static final String API =
            "https://tapi.pureapk.com/v3/get_app_his_version";

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;
    private final HelperOutput output;
    private final BrowserSession browser;

    ApkPureResolver(DownloadOrchestrator orchestrator, HelperRequest request,
                    Http http, HelperOutput output, BrowserSession browser) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
        this.output = output;
        this.browser = browser;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        IOException headlessError;
        try {
            return resolveHeadless();
        } catch (IOException error) {
            headlessError = error;
        }
        if (browser != null) {
            return resolveWithBrowser();
        }
        throw headlessError;
    }

    private DownloadOrchestrator.Staged resolveHeadless() throws IOException {
        if (request.prefersSplitArchive()) {
            return resolveKind(true);
        }
        IOException plainError = null;
        try {
            return resolveKind(false);
        } catch (IOException error) {
            plainError = error;
        }
        if (request.allowSplitArchive) {
            try {
                return resolveKind(true);
            } catch (IOException splitError) {
                throw new IOException("APKPure plain failed: "
                        + message(plainError) + "; split failed: " + message(splitError));
            }
        }
        throw plainError;
    }

    /** Resolves the app page and version download page in the browser. */
    DownloadOrchestrator.Staged resolveWithBrowser() throws IOException {
        if (browser == null) {
            throw new IOException("APKPure requires browser verification");
        }
        output.progress(null, null, "Searching APKPure in the browser");
        String searchUrl = "https://apkpure.com/search?q="
                + URLEncoder.encode(request.packageName, StandardCharsets.UTF_8.name());
        String searchHtml = browser.fetchHtml(searchUrl);
        String appUrl = findAppUrl(searchHtml, request.packageName);
        if (appUrl == null) {
            throw new IOException("No matching app on APKPure");
        }
        output.progress(null, null, "Reading APKPure versions");
        String versionsHtml = browser.fetchHtml(appUrl + "/versions");
        String downloadPage = chooseDownloadPage(versionsHtml, appUrl,
                request.versionName);
        if (downloadPage == null) {
            throw new IOException("Requested version not found on APKPure");
        }
        output.progress(null, null, "Opening APKPure download page");
        String pageHtml = browser.fetchHtml(downloadPage);
        List<String> links = findDirectDownloadLinks(pageHtml, request.packageName);
        IOException last = null;
        int tried = 0;
        for (String link : rankDirectLinks(links)) {
            if (++tried > 5) {
                break;
            }
            try {
                HelperFiles.log("Trying APKPure browser link for "
                        + request.versionOrAny());
                return orchestrator.stageFromUrl(link, downloadPage, "APKPure");
            } catch (IOException error) {
                last = error;
                HelperFiles.log("APKPure direct browser link failed", error);
            }
        }
        // Last resort: click the page's own download anchor and capture the
        // browser download.
        try {
            output.progress(null, null, "Starting APKPure download in the browser");
            File dir = orchestrator.newBrowserDownloadDir("apkpure");
            File file = browser.triggerPageDownload(dir, triggerScript(),
                    (done, total) -> output.progress(done,
                            total > 0 ? total : null, "Downloading from apkpure.com"));
            return orchestrator.stageLocalFile(file, "apkpure.com");
        } catch (IOException error) {
            if (last != null) {
                throw new IOException("APKPure browser download failed: "
                        + message(last) + "; click fallback: " + message(error));
            }
            throw error;
        }
    }

    static String findAppUrl(String html, String packageName) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        Matcher matcher = Pattern.compile(
                "href=\"(https?://apkpure\\.com/[^\"]+)\"",
                Pattern.CASE_INSENSITIVE).matcher(html);
        String firstOther = null;
        while (matcher.find()) {
            String link = Http.decodeHtml(matcher.group(1));
            String lower = link.toLowerCase(Locale.US);
            if (lower.contains("/search") || lower.contains("/download")
                    || lower.contains("/howto/") || lower.contains("/news/")
                    || lower.contains("/reviews/") || lower.contains("/apk-downloader")) {
                continue;
            }
            String withoutQuery = link.contains("?") ? link.substring(0, link.indexOf('?')) : link;
            String withoutSlash = withoutQuery.endsWith("/")
                    ? withoutQuery.substring(0, withoutQuery.length() - 1) : withoutQuery;
            if (withoutSlash.toLowerCase(Locale.US).endsWith(
                    "/" + packageName.toLowerCase(Locale.US))) {
                return withoutSlash;
            }
            if (firstOther == null) {
                firstOther = withoutSlash;
            }
        }
        return firstOther;
    }

    static String chooseDownloadPage(String html, String appUrl, String versionName) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        Set<String> links = new LinkedHashSet<>();
        Matcher matcher = Pattern.compile(
                "href=\"(https?://apkpure\\.com/[^\"]*?/download(?:/[^\"]*)?)\"",
                Pattern.CASE_INSENSITIVE).matcher(html);
        while (matcher.find()) {
            String link = Http.decodeHtml(matcher.group(1));
            int query = link.indexOf('?');
            if (query >= 0) {
                link = link.substring(0, query);
            }
            if (link.endsWith("/")) {
                link = link.substring(0, link.length() - 1);
            }
            links.add(link);
        }
        if (links.isEmpty()) {
            return null;
        }
        String base = null;
        if (versionName != null && !versionName.trim().isEmpty()) {
            for (String link : links) {
                int idx = link.indexOf("/download/");
                if (idx < 0) {
                    continue;
                }
                String candidate = link.substring(idx + "/download/".length());
                if (Http.decodeHtml(candidate).equalsIgnoreCase(versionName)) {
                    return link;
                }
                if (ApkValidator.sameVersion(candidate, versionName)) {
                    return link;
                }
            }
            // Some pages expose only the base /download URL (latest build).
            // Use it only when the requested version matches the page title.
            for (String link : links) {
                if (link.endsWith("/download")) {
                    base = link;
                }
            }
            if (base != null && html.toLowerCase(Locale.US).contains(
                    versionName.toLowerCase(Locale.US))) {
                return base;
            }
            return null;
        }
        for (String link : links) {
            if (link.endsWith("/download")) {
                return link;
            }
        }
        for (String link : links) {
            return link;
        }
        return null;
    }

    static List<String> findDirectDownloadLinks(String html, String packageName) {
        List<String> links = new ArrayList<>();
        if (html == null || html.isEmpty() || packageName == null || packageName.isEmpty()) {
            return links;
        }
        String wanted = packageName.toLowerCase(Locale.US);
        Matcher matcher = Pattern.compile(
                "href=\"(https?://(?:d|download)\\.apkpure\\.(?:com|net)/[^\"]+)\"",
                Pattern.CASE_INSENSITIVE).matcher(html);
        while (matcher.find()) {
            String link = Http.decodeHtml(matcher.group(1)).replace(" ", "%20");
            if (!linkMatchesPackage(link, wanted)) {
                continue;
            }
            if (!links.contains(link)) {
                links.add(link);
            }
        }
        return links;
    }

    private static boolean linkMatchesPackage(String link, String packageNameLower) {
        try {
            java.net.URI uri = new java.net.URI(link);
            String path = uri.getPath();
            if (path != null) {
                for (String segment : path.split("/")) {
                    if (segment.isEmpty()) {
                        continue;
                    }
                    String decoded = java.net.URLDecoder.decode(segment,
                            StandardCharsets.UTF_8.name());
                    if (decoded.equalsIgnoreCase(packageNameLower)) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        String lower = link.toLowerCase(Locale.US);
        return lower.contains("package_name=" + packageNameLower)
                || lower.contains("package=" + packageNameLower);
    }

    private List<String> rankDirectLinks(List<String> links) {
        List<String> ordered = new ArrayList<>();
        boolean splitWanted = request.prefersSplitArchive();
        boolean allowSplit = request.allowSplitArchive;
        String preferredAbi = request.preferredAbi();
        long preferredCode = request.preferredCode();
        List<String[]> scored = new ArrayList<>();
        for (String link : links) {
            String upper = link.toUpperCase(Locale.US);
            boolean split = upper.contains("/XAPK/") || upper.contains("/APKS/")
                    || upper.contains("/APKM/");
            if (split && !allowSplit) {
                continue;
            }
            int score = 0;
            if (splitWanted) {
                score += split ? 100 : -100;
            } else {
                score += split ? -10 : 20;
            }
            if (link.contains("nc=" + preferredAbi)) {
                score += 30;
            }
            if (preferredCode > 0 && link.contains("versionCode=" + preferredCode)) {
                score += 40;
            }
            scored.add(new String[]{String.valueOf(score), link});
        }
        scored.sort((a, b) -> Integer.compare(
                Integer.parseInt(b[0]), Integer.parseInt(a[0])));
        for (String[] item : scored) {
            ordered.add(item[1]);
        }
        return ordered;
    }

    private String triggerScript() {
        return clickFallbackScript(request.packageName, request.prefersSplitArchive());
    }

    static String clickFallbackScript(String packageName, boolean prefersSplit) {
        String marker = prefersSplit ? "/XAPK/" : "/APK/";
        String wantedPackage = packageName == null
                ? "" : packageName.toLowerCase(Locale.US);
        return "(function(){"
                + "var pkg=" + JSONObject.quote(wantedPackage) + ";"
                + "var n=0;var t=setInterval(function(){n++;"
                + "if(n>120){clearInterval(t);return;}"
                + "var links=document.querySelectorAll('a[href]');"
                + "for(var i=0;i<links.length;i++){var href=links[i].href||'';"
                + "if(href.indexOf('d.apkpure.com')<0&&href.indexOf('download.apkpure.com')<0)continue;"
                + "if(pkg.length>0){var hl=href.toLowerCase();"
                + "var decodedHl=hl;try{decodedHl=decodeURIComponent(hl);}catch(e){}"
                + "if(decodedHl.indexOf('/'+pkg)<0&&decodedHl.indexOf('package_name='+pkg)<0"
                + "&&decodedHl.indexOf('package='+pkg)<0)continue;}"
                + "if('" + marker + "'.length>1&&href.indexOf('/XAPK/')>=0"
                + "&&'" + marker + "'!=='/XAPK/')continue;"
                + "if('" + marker + "'==='/XAPK/'&&href.indexOf('/XAPK/')<0)continue;"
                + "clearInterval(t);var a=document.createElement('a');"
                + "a.href=href;a.download='';document.body.appendChild(a);a.click();"
                + "return;}},500);})();";
    }

    private DownloadOrchestrator.Staged resolveKind(boolean split) throws IOException {
        IOException directError = null;
        IOException apiError = null;
        boolean hasCode = request.preferredCode() > 0;
        if (hasCode) {
            try {
                return direct(split);
            } catch (IOException error) {
                directError = error;
            }
            try {
                return api(split);
            } catch (IOException error) {
                apiError = error;
            }
        } else {
            try {
                return api(split);
            } catch (IOException error) {
                apiError = error;
            }
            try {
                return direct(split);
            } catch (IOException error) {
                directError = error;
            }
        }
        throw new IOException("APKPure " + (split ? "split" : "plain")
                + " failed (API: " + message(apiError)
                + "; direct: " + message(directError) + ")");
    }

    private DownloadOrchestrator.Staged direct(boolean split) throws IOException {
        String base = split
                ? "https://d.apkpure.com/b/XAPK/"
                : "https://d.apkpure.com/b/APK/";
        String url = base + request.packageName + versionQuery();
        // Direct endpoint redirects to an HTML challenge page when blocked;
        // let the resolver's page/browser fallback handle it instead of
        // navigating the shared browser session to that HTML page.
        return orchestrator.stageFromUrl(url, null, "APKPure", false);
    }

    private String versionQuery() {
        long code = request.preferredCode();
        if (code > 0) {
            return "?versionCode=" + code;
        }
        if (request.isVersionNameRequested()) {
            try {
                return "?version="
                        + URLEncoder.encode(request.versionName, "UTF-8");
            } catch (Exception ignored) {
            }
        }
        return "?version=latest";
    }

    private DownloadOrchestrator.Staged api(boolean split) throws IOException {
        String url = API + "?package_name="
                + URLEncoder.encode(request.packageName, "UTF-8") + "&hl=en";
        Map<String, String> headers = Http.headers(
                "User-Agent", "APKPure/3.20.0 (Android 14)",
                "Ual-Access-Businessid", "projecta",
                "Ual-Access-ProjectA", "{\"device_info\":{\"os_ver\":\"34\"}}",
                "Accept", "application/json");
        String body = http.getText(url, null, headers);
        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (Exception error) {
            throw new IOException("APKPure API returned invalid JSON", error);
        }
        JSONArray list = root.optJSONArray("version_list");
        if (list == null || list.length() == 0) {
            throw new IOException("APKPure API returned no versions");
        }
        long[] codes = request.validationCodes();
        ApkPureAssets.Asset best = ApkPureAssets.pick(
                list, request.versionName, codes, split);
        if (best == null) {
            throw new IOException(split
                    ? "No split archive found for this version on APKPure"
                    : "Requested version not found on APKPure");
        }
        if (best.split() && !split && !request.allowSplitArchive) {
            throw new IOException("APKPure only has a split archive for this version");
        }
        if (best.url == null || best.url.isEmpty()) {
            throw new IOException("APKPure asset has no URL");
        }
        return orchestrator.stageFromUrl(best.url, "https://apkpure.com/", "APKPure");
    }

    private static String message(Throwable error) {
        if (error == null) {
            return "not tried";
        }
        String text = error.getMessage();
        return text == null || text.isEmpty() ? error.getClass().getSimpleName() : text;
    }
}
