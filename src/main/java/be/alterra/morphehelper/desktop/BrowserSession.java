package be.alterra.morphehelper.desktop;

import okhttp3.Cookie;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Visible Chrome/Edge verification window controlled over the Chrome DevTools
 * Protocol. Used only when plain HTTP hits a Cloudflare challenge, so the user
 * can complete a browser check once; the helper then reuses the page HTML and
 * cookies for the remaining requests.
 */
final class BrowserSession {

    private static final String CHALLENGE_MARKERS =
            "just a moment|attention required|checking your browser|"
                    + "verify you are human|verify you are a human|"
                    + "checking if the site connection is secure|"
                    + "complete the security check|enable javascript and cookies|"
                    + "access denied|cf-chl";
    private static final String MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final long PAGE_READY_TIMEOUT_MS = 90_000L;

    private final File profileDir;
    private final Consumer<String> status;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private Process process;
    private int port;
    private WebSocket webSocket;
    private Cdp cdp;
    private String userAgent = Http.USER_AGENT;
    private String mobileUserAgent() {
        String major = "131";
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("Chrome/(\\d+)").matcher(userAgent == null ? "" : userAgent);
        if (matcher.find()) {
            major = matcher.group(1);
        }
        return "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/" + major + ".0.0.0 Mobile Safari/537.36";
    }
    private boolean opened;
    private Thread shutdownHook;
    private volatile Set<String> allowedDocumentHosts;
    private volatile Consumer<JSONObject> extraEventHandler;

    BrowserSession(File profileDir, Consumer<String> status) {
        this.profileDir = profileDir;
        this.status = status;
    }

    synchronized String userAgent() {
        return userAgent;
    }

    synchronized boolean isOpen() {
        return opened && process != null && process.isAlive();
    }

    synchronized void open() throws IOException {
        if (isOpen()) {
            return;
        }
        File browser = findBrowser();
        if (browser == null) {
            throw new IOException("No Chrome, Edge, Chromium, or Brave browser found");
        }
        if (!profileDir.isDirectory() && !profileDir.mkdirs()) {
            throw new IOException("Could not create browser profile folder " + profileDir);
        }
        removeStaleProfileLocks();
        port = freePort();
        List<String> command = new ArrayList<>();
        command.add(browser.getAbsolutePath());
        command.add("--remote-debugging-port=" + port);
        command.add("--remote-debugging-address=127.0.0.1");
        command.add("--remote-allow-origins=*");
        command.add("--user-data-dir=" + profileDir.getAbsolutePath());
        command.add("--no-first-run");
        command.add("--no-default-browser-check");
        command.add("--disable-extensions");
        command.add("--disable-default-apps");
        command.add("--disable-sync");
        command.add("--disable-session-crashed-bubble");
        command.add("--hide-crash-restore-bubble");
        command.add("--safebrowsing-disable-download-protection");
        command.add("--disable-component-update");
        command.add("--disable-background-networking");
        command.add("--disable-features=OptimizationGuideModelDownloading,OptimizationHints");
        command.add("--window-size=1280,900");
        command.add("about:blank");
        HelperFiles.log("Starting browser verification window: " + browser.getName()
                + " path=" + browser.getAbsolutePath()
                + " profile=" + profileDir.getAbsolutePath()
                + " port=" + port);
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        builder.redirectError(ProcessBuilder.Redirect.DISCARD);
        process = builder.start();
        Thread hook = new Thread(() -> {
            Process current = process;
            if (current != null && current.isAlive()) {
                current.destroy();
            }
        }, "morphe-helper-browser-cleanup");
        try {
            Runtime.getRuntime().addShutdownHook(hook);
            shutdownHook = hook;
        } catch (Exception ignored) {
        }
        try {
            waitForDevTools();
            connectToPage();
            enableDomains();
            userAgent = evaluateString("navigator.userAgent");
            opened = true;
            HelperFiles.log("Browser ready: " + userAgent
                    + " pid=" + process.pid() + " port=" + port);
        } catch (IOException error) {
            close();
            throw error;
        }
    }

    /** Switches the tab to a phone-sized Chrome profile for mobile-only flows. */
    private JSONObject savedWindowBounds;
    private int savedWindowId = -1;

    private JSONObject windowForTarget() throws IOException {
        JSONObject info = cdp.send("Browser.getWindowForTarget", new JSONObject());
        return info;
    }

    private void resizeWindow(int width, int height) {
        try {
            JSONObject info = windowForTarget();
            int windowId = info.optInt("windowId", -1);
            if (windowId < 0) {
                return;
            }
            if (savedWindowId < 0) {
                savedWindowId = windowId;
                savedWindowBounds = info.optJSONObject("bounds");
            }
            JSONObject normal = new JSONObject();
            normal.put("windowId", windowId);
            normal.put("bounds", new JSONObject().put("windowState", "normal"));
            try {
                cdp.send("Browser.setWindowBounds", normal);
            } catch (Exception ignored) {
            }
            JSONObject bounds = new JSONObject();
            JSONObject old = info.optJSONObject("bounds");
            if (old != null && old.has("left") && old.has("top")) {
                bounds.put("left", old.opt("left"));
                bounds.put("top", old.opt("top"));
            }
            bounds.put("width", width);
            bounds.put("height", height);
            bounds.put("windowState", "normal");
            JSONObject request = new JSONObject();
            request.put("windowId", windowId);
            request.put("bounds", bounds);
            cdp.send("Browser.setWindowBounds", request);
            HelperFiles.log("Browser window resized to " + width + "x" + height);
        } catch (Exception error) {
            HelperFiles.log("Could not resize browser window", error);
        }
    }

    private void restoreWindow() {
        if (savedWindowId < 0 || savedWindowBounds == null) {
            return;
        }
        try {
            JSONObject bounds = new JSONObject(savedWindowBounds.toString());
            JSONObject request = new JSONObject();
            request.put("windowId", savedWindowId);
            request.put("bounds", bounds);
            cdp.send("Browser.setWindowBounds", request);
            HelperFiles.log("Browser window size restored");
        } catch (Exception error) {
            HelperFiles.log("Could not restore browser window size", error);
        } finally {
            savedWindowId = -1;
            savedWindowBounds = null;
        }
    }

    synchronized void setMobileEmulation(boolean mobile) throws IOException {
        open();
        if (mobile) {
            String chromeMajor = "131";
            java.util.regex.Matcher majorMatcher = java.util.regex.Pattern
                    .compile("Chrome/(\\d+)").matcher(mobileUserAgent());
            if (majorMatcher.find()) {
                chromeMajor = majorMatcher.group(1);
            }
            JSONObject ua = new JSONObject();
            ua.put("userAgent", mobileUserAgent());
            ua.put("platform", "Linux armv8l");
            JSONObject metadata = new JSONObject();
            org.json.JSONArray brands = new org.json.JSONArray();
            brands.put(new JSONObject().put("brand", "Not_A Brand").put("version", "24"));
            brands.put(new JSONObject().put("brand", "Chromium").put("version", chromeMajor));
            brands.put(new JSONObject().put("brand", "Google Chrome").put("version", chromeMajor));
            metadata.put("brands", brands);
            metadata.put("fullVersionList", brands);
            metadata.put("fullVersion", chromeMajor + ".0.0.0");
            metadata.put("platform", "Android");
            metadata.put("platformVersion", "14.0.0");
            metadata.put("architecture", "");
            metadata.put("model", "Pixel 9");
            metadata.put("mobile", true);
            metadata.put("bitness", "");
            metadata.put("wow64", false);
            ua.put("userAgentMetadata", metadata);
            cdp.send("Emulation.setUserAgentOverride", ua);
            JSONObject touch = new JSONObject();
            touch.put("enabled", true);
            touch.put("maxTouchPoints", 5);
            try {
                cdp.send("Emulation.setTouchEmulationEnabled", touch);
            } catch (Exception ignored) {
            }
            resizeWindow(500, 850);
            JSONObject metrics = new JSONObject();
            metrics.put("width", 412);
            metrics.put("height", 760);
            metrics.put("deviceScaleFactor", 2.6);
            metrics.put("mobile", true);
            metrics.put("screenWidth", 412);
            metrics.put("screenHeight", 760);
            cdp.send("Emulation.setDeviceMetricsOverride", metrics);
        } else {
            cdp.send("Emulation.clearDeviceMetricsOverride", new JSONObject());
            JSONObject touch = new JSONObject();
            touch.put("enabled", false);
            try {
                cdp.send("Emulation.setTouchEmulationEnabled", touch);
            } catch (Exception ignored) {
            }
            JSONObject ua = new JSONObject();
            ua.put("userAgent", userAgent);
            cdp.send("Emulation.setUserAgentOverride", ua);
            restoreWindow();
        }
    }

    /**
     * Restricts top-level/iframe document navigation to the given hosts (and
     * subdomains) so ad popunders cannot take the verification tab away.
     * Call with no arguments to disable the guard.
     */
    synchronized void setNavigationGuard(String... hosts) throws IOException {
        open();
        if (hosts == null || hosts.length == 0) {
            if (allowedDocumentHosts != null) {
                allowedDocumentHosts = null;
                try {
                    cdp.send("Fetch.disable", new JSONObject());
                } catch (Exception ignored) {
                }
                HelperFiles.log("Browser navigation guard disabled");
            }
            return;
        }
        allowedDocumentHosts = new HashSet<>(Arrays.asList(hosts));
        JSONObject enable = new JSONObject();
        JSONArray patterns = new JSONArray();
        JSONObject document = new JSONObject();
        document.put("urlPattern", "*");
        document.put("resourceType", "Document");
        document.put("requestStage", "Request");
        patterns.put(document);
        enable.put("patterns", patterns);
        cdp.send("Fetch.enable", enable);
        HelperFiles.log("Browser navigation guard enabled for " + allowedDocumentHosts);
    }

    private void onCdpEvent(JSONObject event) {
        String method = event.optString("method", "");
        if ("Fetch.requestPaused".equals(method)) {
            handlePausedRequest(event.optJSONObject("params"));
            return;
        }
        if (logBrowserDiagnostic(method, event.optJSONObject("params"))) {
            return;
        }
        Consumer<JSONObject> handler = extraEventHandler;
        if (handler != null) {
            try {
                handler.accept(event);
            } catch (Exception ignored) {
            }
        }
    }

    private static boolean logBrowserDiagnostic(String method, JSONObject params) {
        if (params == null) {
            return false;
        }
        try {
            if ("Runtime.exceptionThrown".equals(method)) {
                JSONObject details = params.optJSONObject("exceptionDetails");
                if (details == null) {
                    return true;
                }
                JSONObject exception = details.optJSONObject("exception");
                String text = exception == null ? details.optString("text", "")
                        : exception.optString("description", exception.optString("value", ""));
                if (text.length() > 500) {
                    text = text.substring(0, 500);
                }
                HelperFiles.log("Browser JS exception: " + text);
                return true;
            }
            if ("Runtime.consoleAPICalled".equals(method)) {
                String type = params.optString("type", "");
                if ("error".equals(type) || "warning".equals(type) || "assert".equals(type)) {
                    org.json.JSONArray args = params.optJSONArray("args");
                    StringBuilder text = new StringBuilder();
                    if (args != null) {
                        for (int i = 0; i < args.length() && text.length() < 500; i++) {
                            JSONObject arg = args.optJSONObject(i);
                            if (arg == null) {
                                continue;
                            }
                            String part = arg.has("value") ? arg.optString("value", "")
                                    : arg.optString("description", arg.optString("type", ""));
                            if (text.length() > 0) {
                                text.append(' ');
                            }
                            text.append(part);
                        }
                    }
                    if (text.length() > 500) {
                        text.setLength(500);
                    }
                    HelperFiles.log("Browser console " + type + ": " + text);
                    return true;
                }
                return true;
            }
            if ("Network.loadingFailed".equals(method)) {
                String error = params.optString("errorText", "unknown");
                String type = params.optString("type", "");
                String blocked = params.optString("blockedReason", "");
                if (!"net::ERR_ABORTED".equals(error)) {
                    HelperFiles.log("Browser network failed: type=" + type
                            + " error=" + error
                            + (blocked.isEmpty() ? "" : " blocked=" + blocked));
                }
                return false;
            }
            if ("Log.entryAdded".equals(method)) {
                JSONObject entry = params.optJSONObject("entry");
                if (entry != null && "error".equals(entry.optString("level", ""))) {
                    String text = entry.optString("text", "");
                    if (text.length() > 500) {
                        text = text.substring(0, 500);
                    }
                    HelperFiles.log("Browser log error: " + text);
                }
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void handlePausedRequest(JSONObject params) {
        if (params == null || cdp == null) {
            return;
        }
        String requestId = params.optString("requestId", "");
        JSONObject request = params.optJSONObject("request");
        String url = request == null ? "" : request.optString("url", "");
        String host = Http.hostOf(url);
        Set<String> allowed = allowedDocumentHosts;
        boolean allow = allowed == null || host.isEmpty()
                || url.startsWith("about:") || url.startsWith("chrome:")
                || isAllowedHost(host, allowed);
        JSONObject paramsOut = new JSONObject();
        paramsOut.put("requestId", requestId);
        if (allow) {
            cdp.sendNoWait("Fetch.continueRequest", paramsOut);
        } else {
            HelperFiles.log("Browser navigation guard blocked " + url);
            JSONObject fulfill = new JSONObject();
            fulfill.put("requestId", requestId);
            fulfill.put("responseCode", 204);
            JSONArray headers = new JSONArray();
            headers.put(new JSONObject().put("name", "Content-Length").put("value", "0"));
            fulfill.put("responseHeaders", headers);
            cdp.sendNoWait("Fetch.fulfillRequest", fulfill);
        }
    }

    private static boolean isAllowedHost(String host, Set<String> allowed) {
        String lower = host.toLowerCase(Locale.US);
        for (String base : allowed) {
            if (base == null || base.isEmpty()) {
                continue;
            }
            String lowerBase = base.toLowerCase(Locale.US);
            if (lower.equals(lowerBase) || lower.endsWith("." + lowerBase)) {
                return true;
            }
        }
        return false;
    }

    /** Evaluates a JavaScript expression in the active tab. */
    synchronized String evaluate(String expression) throws IOException {
        open();
        return evaluateString(expression);
    }

    /** Dispatches a trusted left click at viewport coordinates. */
    synchronized void clickAt(double x, double y) throws IOException {
        open();
        cdp.send("Page.bringToFront", new JSONObject());
        JSONObject focus = new JSONObject();
        focus.put("enabled", true);
        try {
            cdp.send("Emulation.setFocusEmulationEnabled", focus);
        } catch (Exception ignored) {
        }
        dispatchApproachMoves(x, y, 0);
        JSONObject down = new JSONObject();
        down.put("type", "mousePressed");
        down.put("x", x);
        down.put("y", y);
        down.put("button", "left");
        down.put("buttons", 1);
        down.put("clickCount", 1);
        cdp.send("Input.dispatchMouseEvent", down);
        JSONObject up = new JSONObject();
        up.put("type", "mouseReleased");
        up.put("x", x);
        up.put("y", y);
        up.put("button", "left");
        up.put("buttons", 0);
        up.put("clickCount", 1);
        cdp.send("Input.dispatchMouseEvent", up);
    }

    private void dispatchApproachMoves(double x, double y, int buttons)
            throws IOException {
        int[] offsetsX = {0, -2, 1, 0};
        int[] offsetsY = {0, 1, -1, 0};
        for (int i = 0; i < offsetsX.length; i++) {
            JSONObject move = new JSONObject();
            move.put("type", "mouseMoved");
            move.put("x", x + offsetsX[i]);
            move.put("y", y + offsetsY[i]);
            if (buttons > 0) {
                move.put("button", "left");
            }
            move.put("buttons", buttons);
            cdp.send("Input.dispatchMouseEvent", move);
            if (i == 0) {
                try {
                    Thread.sleep(35L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    /**
     * Presses the left mouse button at viewport coordinates and keeps it held
     * until {@code releaseWhen} returns true or {@code maxMs} elapses.
     */
    synchronized void pressAndHoldUntil(double x, double y, long maxMs,
                                        java.util.function.BooleanSupplier releaseWhen)
            throws IOException {
        open();
        cdp.send("Page.bringToFront", new JSONObject());
        JSONObject focus = new JSONObject();
        focus.put("enabled", true);
        try {
            cdp.send("Emulation.setFocusEmulationEnabled", focus);
        } catch (Exception ignored) {
        }
        dispatchApproachMoves(x, y, 0);
        JSONObject down = new JSONObject();
        down.put("type", "mousePressed");
        down.put("x", x);
        down.put("y", y);
        down.put("button", "left");
        down.put("buttons", 1);
        down.put("clickCount", 1);
        cdp.send("Input.dispatchMouseEvent", down);
        try {
            long deadline = System.currentTimeMillis() + maxMs;
            long lastMoveAt = 0L;
            int moveTick = 0;
            while (System.currentTimeMillis() < deadline) {
                long now = System.currentTimeMillis();
                if (now - lastMoveAt >= 80L) {
                    lastMoveAt = now;
                    moveTick++;
                    double swayX = ((moveTick % 4) - 1.5) * 1.2;
                    double swayY = ((moveTick % 2) == 0 ? 1.0 : -1.0) * 1.2;
                    JSONObject heldMove = new JSONObject();
                    heldMove.put("type", "mouseMoved");
                    heldMove.put("x", x + swayX);
                    heldMove.put("y", y + swayY);
                    heldMove.put("button", "left");
                    heldMove.put("buttons", 1);
                    cdp.send("Input.dispatchMouseEvent", heldMove);
                }
                boolean done = false;
                try {
                    done = releaseWhen != null && releaseWhen.getAsBoolean();
                } catch (Exception ignored) {
                }
                if (done) {
                    break;
                }
                try {
                    Thread.sleep(30);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        } finally {
            JSONObject up = new JSONObject();
            up.put("type", "mouseReleased");
            up.put("x", x);
            up.put("y", y);
            up.put("button", "left");
            up.put("buttons", 0);
            up.put("clickCount", 1);
            cdp.send("Input.dispatchMouseEvent", up);
        }
    }

    /** Dispatches a trusted touch tap at viewport coordinates. */
    synchronized void tapAt(double x, double y) throws IOException {
        open();
        cdp.send("Page.bringToFront", new JSONObject());
        JSONObject point = new JSONObject();
        point.put("x", x);
        point.put("y", y);
        point.put("radiusX", 1);
        point.put("radiusY", 1);
        point.put("force", 1);
        point.put("id", 1);
        JSONObject start = new JSONObject();
        start.put("type", "touchStart");
        start.put("touchPoints", new JSONArray().put(point));
        cdp.send("Input.dispatchTouchEvent", start);
        JSONObject end = new JSONObject();
        end.put("type", "touchEnd");
        end.put("touchPoints", new JSONArray());
        cdp.send("Input.dispatchTouchEvent", end);
    }

    /**
     * Fetches same-origin HTML with an in-page fetch using the browser's own
     * cookies, avoiding a full page navigation/render for sites that need the
     * browser session. Falls back to {@link #fetchHtml(String)} when the page
     * is not on the same host or the fast fetch is challenged.
     */
    synchronized String fetchHtmlFast(String url) throws IOException {
        open();
        String current;
        try {
            current = evaluateString("location.href");
        } catch (Exception error) {
            current = "";
        }
        String currentHost = Http.hostOf(current == null ? "" : current);
        String targetHost = Http.hostOf(url);
        if (currentHost.isEmpty() || targetHost.isEmpty()
                || !currentHost.equalsIgnoreCase(targetHost)
                || url.contains("/download/?key=")
                || url.contains("/download.php")) {
            return fetchHtml(url);
        }
        long started = System.currentTimeMillis();
        try {
            String script = "(async function(){try{"
                    + "var r=await fetch(" + JSONObject.quote(url) + ",{"
                    + "credentials:'include',"
                    + "headers:{'Accept':'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8'}"
                    + "});"
                    + "var t=await r.text();"
                    + "return JSON.stringify({status:r.status,finalUrl:r.url,text:t});"
                    + "}catch(e){return JSON.stringify({error:String(e)});}})()";
            JSONObject params = new JSONObject();
            params.put("expression", script);
            params.put("returnByValue", true);
            params.put("awaitPromise", true);
            JSONObject response = cdp.send("Runtime.evaluate", params);
            if (!response.has("exceptionDetails")) {
                JSONObject remote = response.optJSONObject("result");
                String value = remote == null ? null : remote.optString("value", null);
                if (value != null && !value.isEmpty()) {
                    JSONObject json = new JSONObject(value);
                    int status = json.optInt("status", 0);
                    String text = json.optString("text", "");
                    String error = json.optString("error", "");
                    if (error.isEmpty() && status >= 200 && status < 300
                            && text != null && !text.isEmpty()
                            && !looksBlockedHtml(text)) {
                        HelperFiles.log("Browser fast-fetched " + url + " ("
                                + text.length() + " chars, HTTP " + status + ", "
                                + (System.currentTimeMillis() - started) + " ms)");
                        return text;
                    }
                    HelperFiles.log("Browser fast fetch unusable for " + url
                            + " (status=" + status + " chars=" + text.length()
                            + (error.isEmpty() ? "" : " error=" + error) + "); using full navigation");
                }
            }
        } catch (Exception error) {
            HelperFiles.log("Browser fast fetch failed; using full navigation", error);
        }
        return fetchHtml(url);
    }

    /** Loads a URL in the browser window and returns the resolved DOM HTML. */
    synchronized String fetchHtml(String url) throws IOException {
        open();
        long started = System.currentTimeMillis();
        try {
            HelperFiles.log("Browser navigating to " + url);
            JSONObject params = new JSONObject();
            params.put("url", url);
            cdp.send("Page.navigate", params);
            waitForPage(url);
            String html = evaluateString(
                    "document.documentElement ? document.documentElement.outerHTML : ''");
            if (looksBlockedHtml(html)) {
                HelperFiles.log("Browser page looks blocked; clearing cookies for "
                        + Http.hostOf(url) + " and reloading once");
                clearCookiesForHost(Http.hostOf(url));
                cdp.send("Page.navigate", params);
                waitForPage(url);
                html = evaluateString(
                        "document.documentElement ? document.documentElement.outerHTML : ''");
            }
            if (looksBlockedHtml(html)) {
                throw new IOException("Browser page is blocked by site protection ("
                        + Http.hostOf(url) + ", " + (html == null ? 0 : html.length())
                        + " chars)");
            }
            if (html == null || html.isEmpty()) {
                throw new IOException("Browser returned an empty page for " + url);
            }
            HelperFiles.log("Browser loaded " + url + " (" + html.length() + " chars, "
                    + (System.currentTimeMillis() - started) + " ms)");
            return html;
        } catch (IOException error) {
            HelperFiles.log("Browser page load failed", error);
            throw error;
        }
    }

    private static boolean looksBlockedHtml(String html) {
        if (html == null || html.isEmpty()) {
            return true;
        }
        String lower = html.toLowerCase(Locale.US);
        return lower.contains("sorry, you have been blocked")
                || lower.contains("error 1020")
                || lower.contains("attention required! | cloudflare")
                || lower.contains("enable javascript and cookies to continue")
                || lower.contains("just a moment...")
                || lower.contains("verify you are human");
    }

    private void clearCookiesForHost(String host) {
        if (host == null || host.isEmpty()) {
            return;
        }
        try {
            JSONArray urls = new JSONArray();
            urls.put("https://" + host);
            if (host.startsWith("www.")) {
                urls.put("https://" + host.substring(4));
            } else {
                urls.put("https://www." + host);
            }
            JSONObject request = new JSONObject();
            request.put("urls", urls);
            JSONObject result = cdp.send("Network.getCookies", request);
            JSONArray cookies = result.optJSONArray("cookies");
            if (cookies == null) {
                return;
            }
            int removed = 0;
            for (int i = 0; i < cookies.length(); i++) {
                JSONObject cookie = cookies.optJSONObject(i);
                if (cookie == null) {
                    continue;
                }
                JSONObject remove = new JSONObject();
                remove.put("name", cookie.optString("name"));
                remove.put("domain", cookie.optString("domain"));
                remove.put("path", cookie.optString("path", "/"));
                cdp.send("Network.deleteCookies", remove);
                removed++;
            }
            HelperFiles.log("Cleared " + removed + " cookie(s) for " + host);
        } catch (Exception error) {
            HelperFiles.log("Could not clear cookies for " + host, error);
        }
    }

    /** Cookies from the browser profile so OkHttp can reuse the clearance. */
    synchronized List<Cookie> cookies() {
        List<Cookie> result = new ArrayList<>();
        if (cdp == null) {
            return result;
        }
        try {
            JSONObject response = cdp.send("Network.getAllCookies", new JSONObject());
            JSONArray list = response.optJSONArray("cookies");
            if (list == null) {
                return result;
            }
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String name = item.optString("name", "");
                String value = item.optString("value", "");
                String domain = item.optString("domain", "");
                if (name.isEmpty() || domain.isEmpty()) {
                    continue;
                }
                if (domain.startsWith(".")) {
                    domain = domain.substring(1);
                }
                Cookie.Builder builder = new Cookie.Builder()
                        .name(name)
                        .value(value)
                        .domain(domain)
                        .path(item.optString("path", "/"));
                double expires = item.optDouble("expires", -1);
                if (expires > 0) {
                    builder.expiresAt((long) (expires * 1000.0));
                }
                if (item.optBoolean("secure", false)) {
                    builder.secure();
                }
                if (item.optBoolean("httpOnly", false)) {
                    builder.httpOnly();
                }
                result.add(builder.build());
            }
        } catch (Exception error) {
            HelperFiles.log("Could not read browser cookies", error);
        }
        return result;
    }

    synchronized void close() {
        HelperFiles.log("Closing browser session"
                + (process == null ? "" : " pid=" + process.pid()));
        try {
            if (cdp != null) {
                try {
                    cdp.send("Browser.close", new JSONObject());
                } catch (Exception ignored) {
                }
            }
        } finally {
            if (webSocket != null) {
                try {
                    webSocket.abort();
                } catch (Exception ignored) {
                }
            }
            if (process != null) {
                try {
                    if (!process.waitFor(2, TimeUnit.SECONDS)) {
                        process.destroy();
                        if (!process.waitFor(1, TimeUnit.SECONDS)) {
                            process.destroyForcibly();
                        }
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    process.destroyForcibly();
                }
            }
            Thread hook = shutdownHook;
            shutdownHook = null;
            if (hook != null) {
                try {
                    Runtime.getRuntime().removeShutdownHook(hook);
                } catch (IllegalStateException ignored) {
                }
            }
            webSocket = null;
            cdp = null;
            process = null;
            opened = false;
        }
    }

    private void waitForPage(String requestedUrl) throws IOException {
        long started = System.currentTimeMillis();
        long deadline = started + PAGE_READY_TIMEOUT_MS;
        long lastStatusAt = 0;
        String lastTitle = "";
        boolean challengeLogged = false;
        while (System.currentTimeMillis() < deadline) {
            JSONObject state = pageState();
            if (state != null) {
                String ready = state.optString("ready", "");
                String title = state.optString("title", "");
                String href = state.optString("url", "");
                String text = state.optString("text", "");
                lastTitle = title;
                boolean challenge = isChallenge(title, text, href);
                if (challenge && !challengeLogged) {
                    challengeLogged = true;
                    HelperFiles.log("Browser challenge detected for " + requestedUrl
                            + ": title=" + title + " url=" + href);
                }
                if ("complete".equals(ready) && !challenge) {
                    if (href.startsWith("chrome-error://")) {
                        throw new IOException("Browser could not load " + requestedUrl);
                    }
                    HelperFiles.log("Browser page ready: title=" + title
                            + " url=" + href + " elapsedMs="
                            + (System.currentTimeMillis() - started)
                            + (challengeLogged ? " (challenge cleared)" : ""));
                    // Give scripts a tiny moment to finish wiring download links.
                    sleep(250);
                    return;
                }
                if (challenge) {
                    long now = System.currentTimeMillis();
                    if (now - lastStatusAt > 8_000L) {
                        lastStatusAt = now;
                        status.accept("Complete the browser check to continue");
                    }
                }
            }
            sleep(500);
        }
        HelperFiles.log("Browser verification timed out for " + requestedUrl
                + " title=" + lastTitle + " elapsedMs="
                + (System.currentTimeMillis() - started));
        throw new IOException("Browser verification timed out"
                + (lastTitle.isEmpty() ? "" : " (" + lastTitle + ")"));
    }

    private JSONObject pageState() {
        try {
            String json = evaluateString(
                    "(function(){"
                            + "var text=document.body?document.body.innerText.slice(0,1500):'';"
                            + "return JSON.stringify({ready:document.readyState,"
                            + "title:document.title||'',url:location.href||'',text:text});"
                            + "})()");
            if (json == null) {
                return null;
            }
            return new JSONObject(json);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isChallenge(String title, String text, String href) {
        String combined = ((title == null ? "" : title) + "\n"
                + (text == null ? "" : text) + "\n"
                + (href == null ? "" : href)).toLowerCase(Locale.US);
        if (combined.contains("/cdn-cgi/challenge-platform")
                || combined.contains("challenges.cloudflare.com")) {
            return true;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                CHALLENGE_MARKERS, java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(combined);
        return matcher.find();
    }

    private void waitForDevTools() throws IOException {
        long deadline = System.currentTimeMillis() + 15_000L;
        Exception last = null;
        while (System.currentTimeMillis() < deadline) {
            if (process != null && !process.isAlive()) {
                throw new IOException("Browser exited before DevTools was ready");
            }
            try {
                HttpResponse<String> response = http.send(
                        HttpRequest.newBuilder(
                                        URI.create("http://127.0.0.1:" + port + "/json/version"))
                                .timeout(Duration.ofSeconds(2))
                                .GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() / 100 == 2) {
                    return;
                }
            } catch (Exception error) {
                last = error;
            }
            sleep(200);
        }
        throw new IOException("Browser DevTools did not start", last);
    }

    private void connectToPage() throws IOException {
        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline) {
            try {
                HttpResponse<String> response = http.send(
                        HttpRequest.newBuilder(
                                        URI.create("http://127.0.0.1:" + port + "/json/list"))
                                .timeout(Duration.ofSeconds(2))
                                .GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() / 100 == 2) {
                    JSONArray targets = new JSONArray(response.body());
                    String wsUrl = null;
                    for (int i = 0; i < targets.length(); i++) {
                        JSONObject target = targets.optJSONObject(i);
                        if (target != null && "page".equals(target.optString("type"))) {
                            wsUrl = target.optString("webSocketDebuggerUrl", "");
                            if (!wsUrl.isEmpty()) {
                                break;
                            }
                        }
                    }
                    if (wsUrl != null && !wsUrl.isEmpty()) {
                        Cdp listener = new Cdp();
                        webSocket = http.newWebSocketBuilder()
                                .connectTimeout(Duration.ofSeconds(5))
                                .buildAsync(URI.create(wsUrl), listener)
                                .get(10, TimeUnit.SECONDS);
                        cdp = listener;
                        cdp.eventHandler = this::onCdpEvent;
                        return;
                    }
                }
            } catch (Exception ignored) {
            }
            sleep(200);
        }
        throw new IOException("Could not connect to the browser tab");
    }

    private void enableDomains() throws IOException {
        cdp.send("Page.enable", new JSONObject());
        cdp.send("Runtime.enable", new JSONObject());
        cdp.send("Network.enable", new JSONObject());
        try {
            cdp.send("Log.enable", new JSONObject());
        } catch (Exception ignored) {
        }
    }

    /**
     * Downloads a URL through the browser itself (so Cloudflare sees the real
     * browser session) into {@code downloadDir} and returns the completed file.
     */
    synchronized File download(String url, String referer, File downloadDir,
                               Http.ProgressListener listener) throws IOException {
        open();
        prepareDownloads(downloadDir);
        if (referer != null && !referer.isEmpty()) {
            JSONObject headers = new JSONObject();
            headers.put("Referer", referer);
            cdp.send("Network.setExtraHTTPHeaders",
                    new JSONObject().put("headers", headers));
        }

        DownloadState state = new DownloadState(listener);
        extraEventHandler = event -> handleDownloadEvent(state, event);
        try {
            HelperFiles.log("Browser download navigate " + url
                    + " referer=" + (referer == null ? "" : referer));
            JSONObject params = new JSONObject();
            params.put("url", url);
            try {
                JSONObject result = cdp.send("Page.navigate", params);
                String error = result.optString("errorText", "");
                if (!error.isEmpty() && !error.contains("ERR_ABORTED")) {
                    throw new IOException("Browser download navigation failed: " + error);
                }
            } catch (IOException error) {
                // A download navigation often reports ERR_ABORTED even though
                // the download has already started; wait for download events.
                if (!state.started && !state.completed && error.getMessage() != null
                        && !error.getMessage().contains("ERR_ABORTED")) {
                    throw error;
                }
            }
            return waitForBrowserDownload(state, downloadDir, url);
        } finally {
            extraEventHandler = null;
            try {
                cdp.send("Network.setExtraHTTPHeaders",
                        new JSONObject().put("headers", new JSONObject()));
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Runs a page script that clicks a site's own download button and waits
     * for the browser download that follows.
     */
    synchronized File triggerPageDownload(File downloadDir, String script,
                                          Http.ProgressListener listener)
            throws IOException {
        return triggerPageDownload(downloadDir, browser -> evaluateString(script), listener);
    }

    /** Runs a caller-driven browser action and waits for a resulting download. */
    synchronized File triggerPageDownload(File downloadDir, PageAction action,
                                          Http.ProgressListener listener)
            throws IOException {
        open();
        prepareDownloads(downloadDir);
        DownloadState state = new DownloadState(listener);
        extraEventHandler = event -> handleDownloadEvent(state, event);
        try {
            HelperFiles.log("Browser page download trigger " + downloadDir.getAbsolutePath());
            action.run(this);
            return waitForBrowserDownload(state, downloadDir, "page download", 180_000L);
        } finally {
            extraEventHandler = null;
        }
    }

    interface PageAction {
        void run(BrowserSession browser) throws IOException;
    }

    private void prepareDownloads(File downloadDir) throws IOException {
        if (!downloadDir.isDirectory() && !downloadDir.mkdirs()) {
            throw new IOException("Could not create browser download folder " + downloadDir);
        }
        JSONObject behavior = new JSONObject();
        behavior.put("behavior", "allow");
        behavior.put("downloadPath", downloadDir.getAbsolutePath());
        behavior.put("eventsEnabled", true);
        try {
            cdp.send("Browser.setDownloadBehavior", behavior);
        } catch (IOException ignored) {
            behavior.remove("eventsEnabled");
            cdp.send("Page.setDownloadBehavior", behavior);
        }
    }

    private File waitForBrowserDownload(DownloadState state, File downloadDir,
                                        String url) throws IOException {
        return waitForBrowserDownload(state, downloadDir, url, 120_000L, 20_000L);
    }

    private File waitForBrowserDownload(DownloadState state, File downloadDir,
                                        String url, long stallTimeoutMs) throws IOException {
        return waitForBrowserDownload(state, downloadDir, url, stallTimeoutMs,
                stallTimeoutMs);
    }

    private File waitForBrowserDownload(DownloadState state, File downloadDir,
                                        String url, long stallTimeoutMs,
                                        long startTimeoutMs) throws IOException {
        long startedAt = System.currentTimeMillis();
        long deadline = startedAt + 10 * 60_000L;
        long lastProgressAt = startedAt;
        long lastBytes = -1;
        while (System.currentTimeMillis() < deadline) {
            if ("canceled".equals(state.state)) {
                throw new IOException("Browser download was cancelled");
            }
            File completed = findCompletedFile(downloadDir, state.suggestedFilename);
            if ("completed".equals(state.state) || completed != null) {
                File file = completed != null
                        ? completed
                        : (state.suggestedFilename == null ? null
                        : new File(downloadDir, state.suggestedFilename));
                if (file != null && file.isFile() && file.length() > 0) {
                    HelperFiles.log("Browser downloaded " + url + " -> "
                            + file.length() + " bytes");
                    return file;
                }
            }
            long nowBytes = totalBytesIn(downloadDir);
            if (nowBytes != lastBytes) {
                lastBytes = nowBytes;
                lastProgressAt = System.currentTimeMillis();
                if (state.listener != null && !state.started) {
                    state.listener.onProgress(nowBytes, -1L);
                }
            } else if (!state.started && !state.completed
                    && System.currentTimeMillis() - startedAt > startTimeoutMs) {
                throw new IOException("Browser download did not start");
            } else if (System.currentTimeMillis() - lastProgressAt > stallTimeoutMs) {
                throw new IOException("Browser download made no progress");
            }
            sleep(300);
        }
        throw new IOException("Browser download timed out");
    }

    private static void handleDownloadEvent(DownloadState state, JSONObject event) {
        String method = event.optString("method", "");
        JSONObject params = event.optJSONObject("params");
        if (params == null) {
            return;
        }
        if ("Browser.downloadWillBegin".equals(method)) {
            state.started = true;
            state.guid = params.optString("guid", null);
            String name = params.optString("suggestedFilename", "");
            if (!name.isEmpty()) {
                state.suggestedFilename = name;
            }
            HelperFiles.log("Browser download began: suggestedFile=" + name
                    + " url=" + params.optString("url", ""));
        } else if ("Browser.downloadProgress".equals(method)) {
            String guid = params.optString("guid", "");
            if (state.guid != null && !state.guid.isEmpty()
                    && !state.guid.equals(guid)) {
                return;
            }
            String previousState = state.state;
            state.state = params.optString("state", "");
            long received = params.optLong("receivedBytes", -1L);
            long total = params.optLong("totalBytes", -1L);
            if (state.listener != null && received >= 0) {
                state.listener.onProgress(received, total);
            }
            if ("completed".equals(state.state)) {
                state.completed = true;
                if (!"completed".equals(previousState)) {
                    HelperFiles.log("Browser download completed: received="
                            + received + " total=" + total
                            + " file=" + state.suggestedFilename);
                }
            } else if ("canceled".equals(state.state)
                    && !"canceled".equals(previousState)) {
                HelperFiles.log("Browser download canceled by browser");
            }
        }
    }

    private static File findCompletedFile(File dir, String suggestedFilename) {
        if (suggestedFilename != null && !suggestedFilename.isEmpty()) {
            File expected = new File(dir, suggestedFilename);
            if (expected.isFile() && expected.length() > 0) {
                return expected;
            }
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return null;
        }
        for (File file : files) {
            if (file.isFile() && !file.getName().endsWith(".crdownload")
                    && file.length() > 0) {
                return file;
            }
        }
        return null;
    }

    private static long totalBytesIn(File dir) {
        long total = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isFile()) {
                    total += file.length();
                }
            }
        }
        return total;
    }

    private static final class DownloadState {
        final Http.ProgressListener listener;
        volatile String guid;
        volatile String suggestedFilename;
        volatile String state = "";
        volatile boolean started;
        volatile boolean completed;

        DownloadState(Http.ProgressListener listener) {
            this.listener = listener;
        }
    }

    private String evaluateString(String expression) throws IOException {
        JSONObject params = new JSONObject();
        params.put("expression", expression);
        params.put("returnByValue", true);
        params.put("awaitPromise", false);
        JSONObject response = cdp.send("Runtime.evaluate", params);
        if (response.has("exceptionDetails")) {
            throw new IOException("Browser script failed: "
                    + response.optJSONObject("exceptionDetails")
                    .optString("text", "unknown"));
        }
        JSONObject remote = response.optJSONObject("result");
        if (remote == null) {
            return null;
        }
        Object value = remote.opt("value");
        return value == null || value == JSONObject.NULL ? null : String.valueOf(value);
    }

    private void removeStaleProfileLocks() {
        String[] names = {"SingletonLock", "SingletonCookie", "SingletonSocket", "lockfile"};
        for (String name : names) {
            File file = new File(profileDir, name);
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** Finds an installed Chromium-family browser across platforms. */
    static File findBrowser() {
        String override = System.getenv("MORPHE_HELPER_BROWSER");
        if (override != null && !override.trim().isEmpty()) {
            File file = new File(override.trim());
            if (file.isFile()) {
                return file;
            }
        }
        String home = System.getProperty("user.home", "");
        String os = System.getProperty("os.name", "").toLowerCase(Locale.US);
        List<String> candidates = new ArrayList<>();
        if (os.contains("win")) {
            String programFiles = System.getenv("ProgramFiles");
            String programFilesX86 = System.getenv("ProgramFiles(x86)");
            String localAppData = System.getenv("LOCALAPPDATA");
            if (localAppData == null) {
                localAppData = new File(home, "AppData/Local").getAbsolutePath();
            }
            for (String root : new String[]{programFiles, programFilesX86, localAppData}) {
                if (root == null) {
                    continue;
                }
                candidates.add(new File(root,
                        "Google/Chrome/Application/chrome.exe").getPath());
                candidates.add(new File(root,
                        "Microsoft/Edge/Application/msedge.exe").getPath());
                candidates.add(new File(root,
                        "BraveSoftware/Brave-Browser/Application/brave.exe").getPath());
                candidates.add(new File(root,
                        "Chromium/Application/chrome.exe").getPath());
            }
        } else if (os.contains("mac")) {
            candidates.add("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome");
            candidates.add("/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge");
            candidates.add("/Applications/Chromium.app/Contents/MacOS/Chromium");
            candidates.add("/Applications/Brave Browser.app/Contents/MacOS/Brave Browser");
        } else {
            for (String name : new String[]{"google-chrome", "google-chrome-stable",
                    "chromium", "chromium-browser", "microsoft-edge",
                    "microsoft-edge-stable", "brave-browser"}) {
                String found = findOnPath(name);
                if (found != null) {
                    candidates.add(found);
                }
            }
        }
        for (String candidate : candidates) {
            File file = new File(candidate);
            if (file.isFile()) {
                return file;
            }
        }
        return null;
    }

    private static String findOnPath(String name) {
        String path = System.getenv("PATH");
        if (path == null) {
            return null;
        }
        for (String folder : path.split(File.pathSeparator)) {
            File file = new File(folder, name);
            if (file.isFile()) {
                return file.getAbsolutePath();
            }
        }
        return null;
    }

    /** Minimal CDP WebSocket client: request/response correlation and events. */
    private static final class Cdp implements WebSocket.Listener {
        private final AtomicInteger nextId = new AtomicInteger();
        private final Map<Integer, CompletableFuture<JSONObject>> pending =
                new ConcurrentHashMap<>();
        private final StringBuilder buffer = new StringBuilder();
        private volatile WebSocket socket;
        volatile Consumer<JSONObject> eventHandler;

        @Override
        public void onOpen(WebSocket webSocket) {
            this.socket = webSocket;
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            synchronized (buffer) {
                buffer.append(data);
                if (last) {
                    String message = buffer.toString();
                    buffer.setLength(0);
                    handleMessage(message);
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            failAll(new IOException("Browser connection closed: " + reason));
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            failAll(error instanceof IOException
                    ? (IOException) error
                    : new IOException("Browser connection error", error));
        }

        void sendNoWait(String method, JSONObject params) {
            WebSocket ws = socket;
            if (ws == null) {
                return;
            }
            JSONObject request = new JSONObject();
            request.put("id", nextId.incrementAndGet());
            request.put("method", method);
            if (params != null) {
                request.put("params", params);
            }
            try {
                ws.sendText(request.toString(), true);
            } catch (Exception ignored) {
            }
        }

        JSONObject send(String method, JSONObject params) throws IOException {
            WebSocket ws = socket;
            if (ws == null) {
                throw new IOException("Browser connection is not ready");
            }
            int id = nextId.incrementAndGet();
            CompletableFuture<JSONObject> future = new CompletableFuture<>();
            pending.put(id, future);
            JSONObject request = new JSONObject();
            request.put("id", id);
            request.put("method", method);
            if (params != null) {
                request.put("params", params);
            }
            try {
                ws.sendText(request.toString(), true).get(10, TimeUnit.SECONDS);
                JSONObject response = future.get(30, TimeUnit.SECONDS);
                JSONObject error = response.optJSONObject("error");
                if (error != null) {
                    throw new IOException("Browser command " + method + " failed: "
                            + error.optString("message", "unknown"));
                }
                JSONObject result = response.optJSONObject("result");
                return result == null ? new JSONObject() : result;
            } catch (IOException error) {
                throw error;
            } catch (TimeoutException timeout) {
                throw new IOException("Browser command " + method + " timed out", timeout);
            } catch (Exception error) {
                throw new IOException("Browser command " + method + " failed", error);
            } finally {
                pending.remove(id);
            }
        }

        private void handleMessage(String message) {
            try {
                JSONObject json = new JSONObject(message);
                if (!json.has("id")) {
                    Consumer<JSONObject> handler = eventHandler;
                    if (handler != null) {
                        try {
                            handler.accept(json);
                        } catch (Exception ignored) {
                        }
                    }
                    return;
                }
                int id = json.getInt("id");
                CompletableFuture<JSONObject> future = pending.remove(id);
                if (future != null) {
                    future.complete(json);
                }
            } catch (Exception ignored) {
            }
        }

        private void failAll(IOException error) {
            for (CompletableFuture<JSONObject> future : pending.values()) {
                future.completeExceptionally(error);
            }
            pending.clear();
        }
    }
}
