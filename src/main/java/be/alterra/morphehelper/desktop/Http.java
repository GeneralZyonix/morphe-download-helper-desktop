package be.alterra.morphehelper.desktop;

import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Shared headless HTTP client for desktop helper metadata and downloads. */
final class Http {

    static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    static final String MORPHE_USER_AGENT = "Morphe-Manager/1.0";

    interface ProgressListener {
        void onProgress(long downloadedBytes, long totalBytes);
    }

    static final class StatusException extends IOException {
        final int code;

        StatusException(int code, String url) {
            super("HTTP " + code + " for " + url);
            this.code = code;
        }
    }

    static final class MemoryCookieJar implements CookieJar {
        private final List<Cookie> cookies = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public List<Cookie> loadForRequest(HttpUrl url) {
            long now = System.currentTimeMillis();
            List<Cookie> result = new ArrayList<>();
            for (Cookie cookie : cookies) {
                if (cookie.expiresAt() > now && cookie.matches(url)) {
                    result.add(cookie);
                }
            }
            return result;
        }

        @Override
        public void saveFromResponse(HttpUrl url, List<Cookie> cookies) {
            importCookies(cookies);
        }

        void importCookies(List<Cookie> incoming) {
            if (incoming == null || incoming.isEmpty()) {
                return;
            }
            for (Cookie cookie : incoming) {
                cookies.removeIf(existing ->
                        existing.name().equals(cookie.name())
                                && existing.domain().equals(cookie.domain())
                                && existing.path().equals(cookie.path()));
                if (cookie.expiresAt() > System.currentTimeMillis()) {
                    cookies.add(cookie);
                }
            }
        }
    }

    private final MemoryCookieJar cookieJar;
    private final OkHttpClient client;
    private final OkHttpClient downloadClient;
    private final OkHttpClient redirectClient;
    private final OkHttpClient apiClient;
    private String userAgent = USER_AGENT;
    private BrowserSession browser;
    private boolean multiConnectionDownloads = true;
    private int maxConnections = 4;
    private final Map<String, String> browserHtmlCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static final long SEGMENT_MIN_BYTES = 5L * 1024L * 1024L;

    Http() {
        cookieJar = new MemoryCookieJar();
        client = baseBuilder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .callTimeout(45, TimeUnit.SECONDS)
                .build();
        downloadClient = baseBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();
        redirectClient = baseBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
        apiClient = baseBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .callTimeout(4, TimeUnit.SECONDS)
                .build();
    }

    private OkHttpClient.Builder baseBuilder() {
        return new OkHttpClient.Builder()
                .cookieJar(cookieJar)
                .followRedirects(true)
                .followSslRedirects(true);
    }

    /** Enables browser verification for challenge pages and reuses its cookies. */
    void useBrowser(BrowserSession browser) {
        this.browser = browser;
        if (browser != null && browser.userAgent() != null
                && !browser.userAgent().trim().isEmpty()) {
            this.userAgent = browser.userAgent();
        }
    }

    void clearBrowser() {
        this.browser = null;
        browserHtmlCache.clear();
    }

    void configureDownloads(boolean multiConnection, int connections) {
        this.multiConnectionDownloads = multiConnection;
        this.maxConnections = HelperSettings.clampConnections(connections);
    }

    String getText(String url, String referer) throws IOException {
        return getText(url, referer, null);
    }

    String getText(String url, String referer, Map<String, String> extraHeaders)
            throws IOException {
        String host = hostOf(url);
        if (browser != null && (isHost(host, "apkmirror.com")
                || isHost(host, "apkpure.com") || isHost(host, "uptodown.com")
                || isHost(host, "apkcube.com"))) {
            return browserFetch(url);
        }
        return plainGetText(url, referer, extraHeaders);
    }

    private String plainGetText(String url, String referer,
                                Map<String, String> extraHeaders)
            throws IOException {
        String host = hostOf(url);
        Request.Builder builder = new Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9");
        if (referer != null && !referer.isEmpty()) {
            builder.header("Referer", referer);
        }
        if (extraHeaders != null) {
            for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                builder.header(entry.getKey(), entry.getValue());
            }
        }
        HelperFiles.log("GET " + url
                + (referer != null && !referer.isEmpty() ? " referer=" + referer : ""));
        long started = System.currentTimeMillis();
        try (Response response = client.newCall(builder.build()).execute()) {
            long elapsed = System.currentTimeMillis() - started;
            if (!response.isSuccessful()) {
                int code = response.code();
                HelperFiles.log("GET " + url + " -> HTTP " + code
                        + " type=" + response.header("Content-Type")
                        + " length=" + response.header("Content-Length")
                        + " ms=" + elapsed);
                if (browser != null && isBrowserChallengeStatus(code, url)) {
                    response.close();
                    return browserFetch(url);
                }
                throw new StatusException(code, url);
            }
            ResponseBody body = response.body();
            String text = body == null ? "" : body.string();
            HelperFiles.log("GET " + url + " -> HTTP " + response.code()
                    + " type=" + response.header("Content-Type")
                    + " length=" + response.header("Content-Length")
                    + " chars=" + text.length()
                    + " ms=" + (System.currentTimeMillis() - started)
                    + " finalHost=" + hostOf(response.request().url().toString()));
            if (browser != null && looksLikeChallengeHtml(text)) {
                return browserFetch(url);
            }
            return text;
        } catch (IOException error) {
            if (!(error instanceof StatusException)) {
                HelperFiles.log("GET " + url + " failed: "
                        + error.getClass().getSimpleName()
                        + (error.getMessage() == null ? "" : ": " + error.getMessage())
                        + " ms=" + (System.currentTimeMillis() - started));
            }
            throw error;
        }
    }

    private String browserFetch(String url) throws IOException {
        String cached = browserHtmlCache.get(url);
        if (cached != null) {
            HelperFiles.log("Using cached browser HTML for " + url);
            return cached;
        }
        boolean apkMirror = isHost(hostOf(url), "apkmirror.com");
        HelperFiles.log("Using browser verification for " + url);
        String html = apkMirror ? browser.fetchHtmlFast(url) : browser.fetchHtml(url);
        java.util.List<Cookie> cookies = browser.cookies();
        HelperFiles.log("Browser returned " + (html == null ? 0 : html.length())
                + " chars and " + cookies.size() + " cookie(s) for " + url);
        cookieJar.importCookies(cookies);
        if (html != null && !html.isEmpty()) {
            browserHtmlCache.put(url, html);
        }
        return html;
    }

    private static boolean isBrowserChallengeStatus(int code, String url) {
        if (code != 403 && code != 503 && code != 429) {
            return false;
        }
        String host = hostOf(url);
        return isHost(host, "apkmirror.com")
                || isHost(host, "apkpure.com")
                || isHost(host, "uptodown.com")
                || isHost(host, "apkcube.com");
    }

    private static boolean looksLikeChallengeHtml(String html) {
        if (html == null || html.isEmpty()) {
            return false;
        }
        String lower = html.toLowerCase(Locale.US);
        return lower.contains("/cdn-cgi/challenge-platform")
                || lower.contains("just a moment")
                || lower.contains("attention required! | cloudflare")
                || lower.contains("cf-chl")
                || lower.contains("checking your browser");
    }

    /** Follows redirects with GET and returns the final URL. */
    String finalUrl(String url) throws IOException {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new StatusException(response.code(), url);
            }
            String finalUrl = response.request().url().toString();
            HelperFiles.log("Resolved final URL " + url + " -> " + finalUrl
                    + " (HTTP " + response.code() + ")");
            return finalUrl;
        }
    }

    /**
     * Resolves Morphe's public resolver API without automatic redirects until
     * it leaves api.morphe.software. Mirrors the Android app.
     */
    String resolveMorpheApiRedirect(String url) throws IOException {
        String current = url;
        for (int i = 0; i < 6; i++) {
            Request request = new Request.Builder()
                    .url(current)
                    .header("User-Agent", MORPHE_USER_AGENT)
                    .head()
                    .build();
            try (Response response = apiClient.newCall(request).execute()) {
                String location = response.header("Location");
                HelperFiles.log("Morphe resolver " + current + " -> HTTP "
                        + response.code() + " location=" + location);
                if (location == null || location.isEmpty()) {
                    return isHost(hostOf(current), "api.morphe.software") ? null : current;
                }
                current = new URL(new URL(current), location).toString();
                if (!isHost(hostOf(current), "api.morphe.software")) {
                    return current;
                }
            }
        }
        return null;
    }

    /** Downloads into a .part file with resume/progress and optional segments. */
    long download(File part, String url, String referer, ProgressListener listener)
            throws IOException {
        File parent = part.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create download folder " + parent);
        }
        if (multiConnectionDownloads && (!part.exists() || part.length() == 0)) {
            try {
                long segmented = downloadSegmented(part, url, referer, listener);
                if (segmented >= 0) {
                    return segmented;
                }
            } catch (IOException error) {
                HelperFiles.log("Segmented download unavailable; using single stream",
                        error);
            }
        }
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            long existing = part.isFile() ? part.length() : 0L;
            boolean append = existing > 0;
            Request.Builder builder = new Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept", "*/*")
                    .header("Accept-Language", "en-US,en;q=0.9");
            if (referer != null && !referer.isEmpty()) {
                builder.header("Referer", referer);
            }
            if (append) {
                builder.header("Range", "bytes=" + existing + "-");
            }
            long attemptStarted = System.currentTimeMillis();
            HelperFiles.log("DOWNLOAD " + url + (append ? " (resume at " + existing + ")" : "")
                    + " attempt=" + attempt);
            try (Response response = downloadClient.newCall(builder.build()).execute()) {
                int code = response.code();
                if (code == 416 && append) {
                    // Stale or corrupt partial file: start over.
                    //noinspection ResultOfMethodCallIgnored
                    part.delete();
                    throw new IOException("Range not satisfiable; restarting download");
                }
                if (!response.isSuccessful()) {
                    throw new StatusException(code, url);
                }
                String contentType = response.header("Content-Type");
                if (contentType != null
                        && contentType.toLowerCase(Locale.US).contains("text/html")) {
                    throw new IOException("Server returned HTML instead of an APK");
                }
                ResponseBody body = response.body();
                if (body == null) {
                    throw new IOException("Empty response");
                }
                HelperFiles.log("DOWNLOAD " + url + " -> HTTP " + code
                        + " type=" + contentType
                        + " length=" + body.contentLength()
                        + " contentDisposition=" + response.header("Content-Disposition")
                        + " server=" + response.header("Server")
                        + " acceptRanges=" + response.header("Accept-Ranges")
                        + " contentRange=" + response.header("Content-Range")
                        + " finalHost=" + hostOf(response.request().url().toString()));
                boolean resume = append && code == 206;
                long bodyLength = body.contentLength();
                long total = bodyLength >= 0 ? (resume ? existing + bodyLength : bodyLength) : -1L;
                long written = resume ? existing : 0L;
                if (listener != null) {
                    listener.onProgress(written, total);
                }
                try (InputStream input = body.byteStream();
                     OutputStream output = new FileOutputStream(part, resume)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        output.write(buffer, 0, read);
                        written += read;
                        if (listener != null) {
                            listener.onProgress(written, total);
                        }
                    }
                }
                HelperFiles.log("Downloaded " + url + " -> " + written + " bytes in "
                        + (System.currentTimeMillis() - attemptStarted) + " ms");

                return written;
            } catch (IOException error) {
                last = error;
                HelperFiles.log("Download attempt " + attempt + " failed for " + url
                        + " after " + (System.currentTimeMillis() - attemptStarted)
                        + " ms: " + error.getClass().getSimpleName()
                        + (error.getMessage() == null ? "" : ": " + error.getMessage()));
                if (error instanceof StatusException) {
                    int code = ((StatusException) error).code;
                    if (code >= 400 && code < 500 && code != 408 && code != 429) {
                        throw error;
                    }
                }
                if (error.getMessage() != null
                        && error.getMessage().contains("HTML instead of an APK")) {
                    throw error;
                }
                if (attempt < 3) {
                    HelperFiles.log("Download interrupted (attempt " + attempt + "/3)", error);
                    try {
                        Thread.sleep(800L * attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Interrupted", interrupted);
                    }
                }
            }
        }
        throw last == null ? new IOException("Download failed") : last;
    }

    /**
     * Downloads a large file over several HTTP Range connections. Returns -1
     * when the server/file is not suitable, so the caller falls back to the
     * normal resumable single stream.
     */
    private long downloadSegmented(File part, String url, String referer,
                                   ProgressListener listener) throws IOException {
        Request.Builder probe = new Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-0");
        if (referer != null && !referer.isEmpty()) {
            probe.header("Referer", referer);
        }
        long total;
        try (Response response = downloadClient.newCall(probe.build()).execute()) {
            int code = response.code();
            HelperFiles.log("Segmented probe " + url + " -> HTTP " + code
                    + " contentRange=" + response.header("Content-Range")
                    + " type=" + response.header("Content-Type"));
            if (code == 403 || code == 429) {
                throw new StatusException(code, url);
            }
            if (code != 206) {
                return -1L;
            }
            total = contentRangeTotal(response.header("Content-Range"));
            if (total < SEGMENT_MIN_BYTES) {
                HelperFiles.log("Segmented download skipped: total=" + total);
                return -1L;
            }
        }
        int connections = Math.max(2, Math.min(maxConnections,
                (int) Math.max(2L, total / (1024L * 1024L))));
        connections = Math.min(connections, maxConnections);
        long chunk = (total + connections - 1L) / connections;
        List<File> segments = new ArrayList<>();
        List<Future<?>> futures = new ArrayList<>();
        List<long[]> ranges = new ArrayList<>();
        for (int i = 0; i < connections; i++) {
            long start = i * chunk;
            if (start >= total) {
                break;
            }
            long end = Math.min(total - 1L, start + chunk - 1L);
            File seg = new File(part.getParentFile(), part.getName() + ".seg" + i);
            if (seg.exists()) {
                //noinspection ResultOfMethodCallIgnored
                seg.delete();
            }
            segments.add(seg);
            ranges.add(new long[]{start, end});
        }
        if (segments.size() < 2) {
            return -1L;
        }
        long segmentedStarted = System.currentTimeMillis();
        HelperFiles.log("Segmented download: " + segments.size()
                + " connections, " + total + " bytes, ranges=" + ranges.size());
        AtomicLong done = new AtomicLong();
        ExecutorService pool = Executors.newFixedThreadPool(segments.size());
        boolean success = false;
        try {
            for (int i = 0; i < segments.size(); i++) {
                final File seg = segments.get(i);
                final long start = ranges.get(i)[0];
                final long end = ranges.get(i)[1];
                futures.add(pool.submit(() -> {
                    downloadSegment(url, referer, seg, start, end, total, done, listener);
                    return null;
                }));
            }
            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (Exception error) {
                    for (Future<?> other : futures) {
                        other.cancel(true);
                    }
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    throw new IOException("Segmented download failed: "
                            + cause.getMessage(), cause);
                }
            }
            success = true;
        } finally {
            pool.shutdownNow();
            if (!success) {
                for (File seg : segments) {
                    //noinspection ResultOfMethodCallIgnored
                    seg.delete();
                }
            }
        }
        try (OutputStream output = new FileOutputStream(part, false)) {
            for (File seg : segments) {
                Files.copy(seg.toPath(), output);
            }
        } finally {
            for (File seg : segments) {
                //noinspection ResultOfMethodCallIgnored
                seg.delete();
            }
        }
        long length = part.length();
        if (length != total) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new IOException("Segmented download size mismatch");
        }
        if (listener != null) {
            listener.onProgress(total, total);
        }
        HelperFiles.log("Segmented download complete: " + length + " bytes in "
                + (System.currentTimeMillis() - segmentedStarted) + " ms");
        return length;
    }

    private void downloadSegment(String url, String referer, File seg,
                                 long start, long end, long total,
                                 AtomicLong done, ProgressListener listener)
            throws IOException {
        long expected = end - start + 1L;
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                Request.Builder builder = new Request.Builder()
                        .url(url)
                        .header("User-Agent", userAgent)
                        .header("Accept", "*/*")
                        .header("Accept-Encoding", "identity")
                        .header("Range", "bytes=" + start + "-" + end);
                if (referer != null && !referer.isEmpty()) {
                    builder.header("Referer", referer);
                }
                try (Response response = downloadClient.newCall(builder.build()).execute()) {
                    if (response.code() != 206) {
                        throw new StatusException(response.code(), url);
                    }
                    String contentRange = response.header("Content-Range", "");
                    if (contentRange == null
                            || !contentRange.toLowerCase(Locale.US)
                            .startsWith("bytes " + start + "-" + end + "/")) {
                        throw new IOException("Unexpected Content-Range: " + contentRange);
                    }
                    ResponseBody body = response.body();
                    if (body == null) {
                        throw new IOException("Empty segment response");
                    }
                    long written = 0;
                    try (InputStream input = body.byteStream();
                         OutputStream output = new FileOutputStream(seg, false)) {
                        byte[] buffer = new byte[64 * 1024];
                        int read;
                        while ((read = input.read(buffer)) != -1) {
                            output.write(buffer, 0, read);
                            written += read;
                            if (written > expected) {
                                throw new IOException("Segment exceeded its range");
                            }
                            long current = done.addAndGet(read);
                            if (listener != null) {
                                listener.onProgress(current, total);
                            }
                        }
                    }
                    if (written != expected) {
                        throw new IOException("Segment length mismatch");
                    }
                    return;
                }
            } catch (IOException error) {
                last = error;
                HelperFiles.log("Segment " + start + "-" + end + " attempt "
                        + attempt + " failed: " + error.getClass().getSimpleName()
                        + (error.getMessage() == null ? "" : ": " + error.getMessage()));
                //noinspection ResultOfMethodCallIgnored
                seg.delete();
                if (error.getMessage() != null
                        && error.getMessage().contains("HTTP 403")) {
                    throw error;
                }
                if (attempt < 3) {
                    sleepQuietly(500L * attempt);
                }
            }
        }
        throw last == null ? new IOException("Segment failed") : last;
    }

    private static long contentRangeTotal(String contentRange) {
        if (contentRange == null) {
            return -1L;
        }
        int slash = contentRange.lastIndexOf('/');
        if (slash < 0 || slash + 1 >= contentRange.length()) {
            return -1L;
        }
        try {
            return Long.parseLong(contentRange.substring(slash + 1).trim());
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    static String hostOf(String url) {
        try {
            String host = new URL(url).getHost();
            return host == null ? "" : host.toLowerCase(Locale.US);
        } catch (Exception ignored) {
            return "";
        }
    }

    static boolean isHost(String host, String base) {
        if (host == null || base == null) {
            return false;
        }
        String lowerHost = host.toLowerCase(Locale.US);
        String lowerBase = base.toLowerCase(Locale.US);
        return lowerHost.equals(lowerBase) || lowerHost.endsWith("." + lowerBase);
    }

    static Map<String, String> headers(String... pairs) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    static String decodeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&amp;", "&")
                .replace("&#038;", "&")
                .replace("&#39;", "'")
                .replace("&quot;", "\"")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ");
    }

    static String firstMatch(String html, String regex) {
        if (html == null) {
            return null;
        }
        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile(regex,
                        java.util.regex.Pattern.CASE_INSENSITIVE
                                | java.util.regex.Pattern.DOTALL).matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

}
