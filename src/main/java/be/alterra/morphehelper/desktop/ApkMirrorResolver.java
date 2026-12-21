package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.Locale;

/** Headless APKMirror source: search, version/variant selection, key page, download. */
final class ApkMirrorResolver implements ApkMirrorSource.Host {

    private static final String BASE = "https://www.apkmirror.com";

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;
    private final HelperOutput output;

    ApkMirrorResolver(DownloadOrchestrator orchestrator, HelperRequest request,
                      Http http, HelperOutput output) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
        this.output = output;
    }

    DownloadOrchestrator.Staged resolveSearch() throws IOException {
        String url = BASE + "/?s=" + URLEncoder.encode(request.packageName, "UTF-8");
        return resolveUrl(url);
    }

    DownloadOrchestrator.Staged resolveUrl(String input) throws IOException {
        String url = absolute(input.trim());
        String lower = url.toLowerCase(Locale.US);
        if (lower.contains("/download.php?")) {
            return orchestrator.stageFromUrl(url, null, "APKMirror");
        }
        if (lower.contains("/download/?key=")) {
            return wrap(ApkMirrorSource.keyPage(
                    url, request.packageName, request.versionName, request.fileType, this), url);
        }
        if (lower.contains("-android-apk-download/")) {
            String releaseUrl = ApkMirrorSearch.parentReleaseUrl(url);
            if (releaseUrl != null) {
                try {
                    String releaseHtml = http.getText(releaseUrl, null);
                    ApkMirrorSearch.Variant variant = chooseVariant(
                            releaseHtml, request.fileType, request.supportedAbis,
                            request.validationCodes(), deviceSdk(),
                            request.allowSplitArchive);
                    if (variant != null) {
                        return wrap(ApkMirrorSource.variantPage(
                                absolute(variant.url), request.packageName,
                                request.versionName, request.fileType,
                                variant.bundle, this), url);
                    }
                } catch (IOException error) {
                    HelperFiles.log("APKMirror release page failed", error);
                }
            }
            return wrap(ApkMirrorSource.variantPage(
                    url, request.packageName, request.versionName,
                    request.fileType, this), url);
        }
        if (lower.contains("-release/")) {
            String html = http.getText(url, null);
            ApkMirrorSearch.Variant variant = chooseVariant(
                    html, request.fileType, request.supportedAbis,
                    request.validationCodes(), deviceSdk(), request.allowSplitArchive);
            if (variant == null) {
                throw new IOException("No matching APKMirror variant");
            }
            return wrap(ApkMirrorSource.variantPage(
                    absolute(variant.url), request.packageName, request.versionName,
                    request.fileType, variant.bundle, this), url);
        }
        if (lower.matches(".*/apk/[^/]+/[^/]+/?$")) {
            String appPath = pathOf(url);
            String appHtml = http.getText(url, null);
            if (!ApkMirrorSearch.pageMatchesPackage(appHtml, request.packageName)) {
                throw new IOException("APKMirror app page is "
                        + ApkMirrorSearch.playPackage(appHtml)
                        + ", expected " + request.packageName);
            }
            String versionUrl = ApkMirrorSearch.findVersionUrl(
                    appHtml, appPath, request.versionName);
            if (versionUrl == null && request.isVersionNameRequested()) {
                versionUrl = ApkMirrorSource.findExactVersionUrl(
                        appPath, appHtml, request.versionName, url, this);
            }
            if (versionUrl == null) {
                throw new IOException("No APKMirror version found");
            }
            ApkMirrorSearch.Variant variant = chooseVariant(
                    http.getText(absolute(versionUrl), url),
                    request.fileType, request.supportedAbis,
                    request.validationCodes(), deviceSdk(), request.allowSplitArchive);
            if (variant == null) {
                throw new IOException("No matching APKMirror variant");
            }
            return wrap(ApkMirrorSource.variantPage(
                    absolute(variant.url), request.packageName, request.versionName,
                    request.fileType, variant.bundle, this), url);
        }

        // Search URL or any other APKMirror page: resolve the first result.
        String searchHtml = http.getText(url, null);
        if ((lower.contains("?s=") || lower.contains("/search"))
                && !ApkMirrorSearch.hasPlausibleMatch(
                searchHtml, request.appName, request.packageName, request.versionName)) {
            throw new IOException("No matching app on APKMirror");
        }
        String firstVersion = ApkMirrorSearch.findBestVersionUrl(
                searchHtml, request.appName, request.packageName, request.versionName);
        if (firstVersion == null) {
            throw new IOException("No matching app on APKMirror");
        }
        String appPath = ApkMirrorSearch.appPath(firstVersion);
        if (appPath.isEmpty()) {
            throw new IOException("APKMirror app path not found");
        }
        String absoluteApp = absolute(appPath);
        String appHtml = http.getText(absoluteApp, url);
        if (!ApkMirrorSearch.pageMatchesPackage(appHtml, request.packageName)) {
            throw new IOException("APKMirror app page is "
                    + ApkMirrorSearch.playPackage(appHtml)
                    + ", expected " + request.packageName);
        }
        String appVersion = ApkMirrorSearch.findVersionUrl(
                appHtml, appPath, request.versionName);
        if (appVersion == null && request.isVersionNameRequested()) {
            appVersion = ApkMirrorSource.findExactVersionUrl(
                    appPath, appHtml, request.versionName, absoluteApp, this);
        }
        if (appVersion == null) {
            throw new IOException("No APKMirror version found");
        }
        ApkMirrorSearch.Variant variant = chooseVariant(
                http.getText(absolute(appVersion), absoluteApp),
                request.fileType, request.supportedAbis,
                request.validationCodes(), deviceSdk(), request.allowSplitArchive);
        if (variant == null) {
            throw new IOException("No matching APKMirror variant");
        }
        return wrap(ApkMirrorSource.variantPage(
                absolute(variant.url), request.packageName, request.versionName,
                request.fileType, variant.bundle, this), absoluteApp);
    }

    private DownloadOrchestrator.Staged wrap(File file, String sourceUrl) {
        return new DownloadOrchestrator.Staged(file,
                ArchiveInspector.detect(file),
                orchestrator.sourceHost(sourceUrl));
    }

    // ApkMirrorSource.Host

    @Override
    public String appName() {
        return request.appName;
    }

    @Override
    public long[] versionCodes() {
        return request.validationCodes();
    }

    @Override
    public int deviceSdk() {
        // Morphe Desktop may omit minSdk. When it is present, use it as the
        // target Android API level for filtering variants, matching Android.
        return request.minSdk > 0 ? request.minSdk : Integer.MAX_VALUE;
    }

    @Override
    public boolean allowSplitArchive() {
        return request.allowSplitArchive;
    }

    @Override
    public ApkMirrorSearch.Variant chooseVariant(String versionHtml, String fileType,
                                                 String[] abis, long[] requestedCodes,
                                                 int deviceSdk, boolean allowSplitArchive)
            throws IOException {
        return ApkMirrorSearch.chooseVariantInfo(
                versionHtml, fileType, abis, requestedCodes, deviceSdk,
                allowSplitArchive, true);
    }

    @Override
    public String httpGet(String url, String referer) throws IOException {
        return http.getText(url, referer);
    }

    @Override
    public void status(String message) {
        output.progress(null, null, message);
    }

    @Override
    public boolean isHandoff(IOException error) {
        return false;
    }

    @Override
    public boolean isWebFallback(IOException error) {
        return false;
    }

    @Override
    public void handoffToWeb(String url, String pkg, String version,
                             String fileType) throws IOException {
        throw new IOException("APKMirror needs a browser check at " + url);
    }

    @Override
    public void cacheIcon(String html, String pkg) {
    }

    @Override
    public String cachedAppUrl(String pkg) {
        return null;
    }

    @Override
    public void saveAppUrl(String pkg, String url) {
    }

    @Override
    public void clearAppUrl(String pkg) {
    }

    @Override
    public String firstMatch(String html, String regex) {
        return Http.firstMatch(html, regex);
    }

    @Override
    public String decodeHtml(String value) {
        return Http.decodeHtml(value);
    }

    @Override
    public File downloadFile(String url, String referer, String pkg,
                             String version, String fileType) throws IOException {
        return orchestrator.stageFromUrl(url, referer, "APKMirror").file;
    }

    private static String absolute(String url) {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return url;
        }
        if (url.startsWith("//")) {
            return "https:" + url;
        }
        if (url.startsWith("/")) {
            return BASE + url;
        }
        return BASE + "/" + url;
    }

    private static String pathOf(String url) {
        String value = url;
        int scheme = value.indexOf("://");
        if (scheme >= 0) {
            int slash = value.indexOf('/', scheme + 3);
            value = slash >= 0 ? value.substring(slash) : "/";
        }
        int query = value.indexOf('?');
        if (query >= 0) {
            value = value.substring(0, query);
        }
        int hash = value.indexOf('#');
        if (hash >= 0) {
            value = value.substring(0, hash);
        }
        return value;
    }
}
