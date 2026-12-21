package be.alterra.morphehelper.desktop;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import okhttp3.OkHttpClient;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VirusTotalCheckerTest {

    private HttpServer server;
    private String baseUrl;
    private File sample;
    private final AtomicInteger reportCalls = new AtomicInteger();
    private final AtomicInteger uploadCalls = new AtomicInteger();
    private final AtomicInteger analysisCalls = new AtomicInteger();
    private volatile int reportStatus = 200;
    private volatile int reportMalicious = 0;
    private volatile int reportSuspicious = 0;

    @Before
    public void setUp() throws Exception {
        sample = Files.createTempFile("vt-sample-", ".apk").toFile();
        sample.deleteOnExit();
        byte[] bytes = new byte[2048];
        new Random(7).nextBytes(bytes);
        Files.write(sample.toPath(), bytes);
        reportCalls.set(0);
        uploadCalls.set(0);
        analysisCalls.set(0);
        reportStatus = 200;
        reportMalicious = 0;
        reportSuspicious = 0;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v3/files", exchange -> {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/api/v3/files")) {
                uploadCalls.incrementAndGet();
                if (!"test-key".equals(exchange.getRequestHeaders().getFirst("x-apikey"))) {
                    send(exchange, 401, "{}");
                    return;
                }
                drain(exchange);
                send(exchange, 201, "{\"data\":{\"id\":\"analysis-1\"}}");
                return;
            }
            reportCalls.incrementAndGet();
            if (!"test-key".equals(exchange.getRequestHeaders().getFirst("x-apikey"))) {
                send(exchange, 401, "{}");
                return;
            }
            if (reportStatus != 200) {
                send(exchange, reportStatus, "{}");
                return;
            }
            int harmless = 60;
            int undetected = 12;
            int total = reportMalicious + reportSuspicious + harmless + undetected;
            String detections = reportMalicious > 0
                    ? "\"last_analysis_results\":{\"EngineA\":{\"category\":\"malicious\",\"result\":\"Trojan.Test\"}}"
                    : "\"last_analysis_results\":{}";
            String json = "{\"data\":{\"attributes\":{"
                    + "\"last_analysis_stats\":{\"malicious\":" + reportMalicious
                    + ",\"suspicious\":" + reportSuspicious
                    + ",\"harmless\":" + harmless
                    + ",\"undetected\":" + undetected + "},"
                    + detections + "}}}";
            send(exchange, 200, json);
        });
        server.createContext("/api/v3/analyses/", exchange -> {
            analysisCalls.incrementAndGet();
            if (!"test-key".equals(exchange.getRequestHeaders().getFirst("x-apikey"))) {
                send(exchange, 401, "{}");
                return;
            }
            send(exchange, 200, "{\"data\":{\"attributes\":{\"status\":\"completed\","
                    + "\"stats\":{\"malicious\":2,\"suspicious\":1,\"harmless\":50,\"undetected\":10}}}}");
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        if (sample != null) {
            sample.delete();
        }
    }

    private VirusTotalChecker checker() {
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build();
        return new VirusTotalChecker(baseUrl, client, 2, 5L);
    }

    private static void drain(HttpExchange exchange) throws IOException {
        byte[] buffer = new byte[4096];
        while (exchange.getRequestBody().read(buffer) != -1) {
            // discard
        }
    }

    private static void send(HttpExchange exchange, int code, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    @Test
    public void disabledByDefaultAndDoesNotCallNetwork() {
        HelperSettings settings = HelperSettings.defaults();
        assertFalse(settings.virusTotalEnabled);
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("disabled", result.status);
        assertEquals(0, reportCalls.get());
    }

    @Test
    public void enabledWithoutKeyReportsMissingKey() {
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("missing-key", result.status);
        assertEquals(0, reportCalls.get());
    }

    @Test
    public void cleanReportIsSummarized() {
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = "test-key";
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("clean", result.status);
        assertEquals(0, result.malicious);
        assertEquals(0, result.suspicious);
        assertEquals(72, result.totalEngines());
        assertEquals(1, reportCalls.get());
        assertTrue(result.summary().contains("no detections")
                || result.logSummary().contains("0 malicious, 0 suspicious of 72 engines"));
        assertEquals("VirusTotal: no detections", result.progressMessage());
        assertEquals(HelperFiles.sha256(sample), result.sha256);
    }

    @Test
    public void detectionsReportListsTopEngines() {
        reportMalicious = 1;
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = "test-key";
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("detections", result.status);
        assertEquals(1, result.malicious);
        assertEquals(1, result.detections.size());
        assertTrue(result.logSummary().contains("EngineA: Trojan.Test"));
        assertTrue(result.progressMessage().contains("1 malicious"));
    }

    @Test
    public void unknownHashWithoutUploadOptInIsNotUploaded() {
        reportStatus = 404;
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = "test-key";
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("not-found", result.status);
        assertEquals(0, uploadCalls.get());
        assertFalse(settings.virusTotalUploadUnknown);
    }

    @Test
    public void unknownHashUploadsAndPollsWhenOptedIn() {
        reportStatus = 404;
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = "test-key";
        settings.virusTotalUploadUnknown = true;
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("detections", result.status);
        assertEquals(2, result.malicious);
        assertEquals(1, result.suspicious);
        assertEquals("analysis-1", result.analysisId);
        assertEquals(1, uploadCalls.get());
        assertEquals(1, analysisCalls.get());
    }

    @Test
    public void uploadIsSkippedForFilesOverPublicLimit() throws Exception {
        File big = Files.createTempFile("vt-big-", ".apk").toFile();
        big.deleteOnExit();
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(big, "rw")) {
            raf.setLength(VirusTotalChecker.PUBLIC_UPLOAD_LIMIT_BYTES + 1);
        }
        reportStatus = 404;
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = "test-key";
        settings.virusTotalUploadUnknown = true;
        VirusTotalChecker.Result result = checker().check(big, settings);
        assertEquals("too-large", result.status);
        assertEquals(0, uploadCalls.get());
        big.delete();
    }

    @Test
    public void invalidApiKeyReportsAuthError() {
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = "wrong-key";
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("auth-error", result.status);
    }

    @Test
    public void rateLimitIsReportedWithoutThrowing() {
        reportStatus = 429;
        HelperSettings settings = HelperSettings.defaults();
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = "test-key";
        VirusTotalChecker.Result result = checker().check(sample, settings);
        assertEquals("rate-limited", result.status);
        assertTrue(result.progressMessage().contains("rate limit"));
    }
}
