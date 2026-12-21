package be.alterra.morphehelper.desktop;

import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ManualLinkAndDetailsTest {

    private String oldDataDir;
    private File workDir;
    private HttpServer server;

    @Before
    public void setUp() throws Exception {
        Messages.configure("en");
        oldDataDir = System.getProperty("morphe.helper.dataDir");
        workDir = Files.createTempDirectory("morphe-manual-test-").toFile();
        workDir.deleteOnExit();
        System.setProperty("morphe.helper.dataDir", new File(workDir, "data").getAbsolutePath());
    }

    @After
    public void tearDown() {
        if (oldDataDir == null) {
            System.clearProperty("morphe.helper.dataDir");
        } else {
            System.setProperty("morphe.helper.dataDir", oldDataDir);
        }
        if (server != null) {
            server.stop(0);
        }
    }

    private static byte[] fixtureApk() throws Exception {
        try (InputStream input = ManualLinkAndDetailsTest.class.getResourceAsStream(
                "/fixtures/example.bin")) {
            assertNotNull(input);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    @Test
    public void checksumsMatchKnownVectorsAndRequireDeletesMismatch() throws Exception {
        File file = new File(workDir, "abc.bin");
        Files.write(file.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        assertEquals("900150983cd24fb0d6963f7d28e17f72", HelperFiles.md5(file));
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", HelperFiles.sha1(file));
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                HelperFiles.sha256(file));
        assertEquals("aabbcc", Checksums.normalizeHex("AA:BB CC"));
        Checksums.require(file, "SHA-256", HelperFiles.sha256(file), "should pass");
        try {
            Checksums.require(file, "MD5", "00000000000000000000000000000000", "mismatch");
            fail("mismatch accepted");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().startsWith("mismatch"));
        }
        assertFalse(file.exists());
    }

    @Test
    public void signatureInspectorHandlesFixtureWithoutThrowing() throws Exception {
        File apk = new File(workDir, "example.apk");
        Files.write(apk.toPath(), fixtureApk());
        ApkSignatureInspector.SignatureInfo info = ApkSignatureInspector.inspect(apk);
        assertNotNull(info);
        assertFalse(info.verifyStatus.isEmpty());
        for (ApkSignatureInspector.CertificateInfo cert : info.certificates) {
            if (!cert.sha256.isEmpty()) {
                assertEquals(64, cert.sha256.length());
            }
        }
        assertTrue(info.summary().contains("status="));
    }

    @Test
    public void manualExtensionlessRedirectLinkDownloadsDirectly() throws Exception {
        final byte[] apk = fixtureApk();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/dl/android/apk", exchange -> {
            exchange.getResponseHeaders().add("Location",
                    "http://127.0.0.1:" + port + "/cdn/telegram-download");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/cdn/telegram-download", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, apk.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(apk);
            }
        });
        server.start();

        File requestDir = new File(workDir, "req-redirect");
        File outputDir = new File(requestDir, "output");
        assertTrue(outputDir.mkdirs());
        HelperRequest request = new HelperRequest(1, "manual-redirect",
                "Morphe Desktop", "2.8.0", "com.example.demo", "Demo", "#1",
                "1.2.3", new long[]{42}, -1L, 24,
                new String[0], new String[]{"arm64-v8a"}, "mobile", null,
                true, false, null, null, outputDir);
        HelperSettings settings = HelperSettings.defaults();
        settings.cacheEnabled = false;
        settings.browserVerification = false;
        settings.sourceOrder.clear();
        settings.sourceOrder.add(HelperSettings.SOURCE_MANUAL);
        settings.disabledSources.addAll(HelperSettings.ALL_SOURCES);
        settings.disabledSources.remove(HelperSettings.SOURCE_MANUAL);
        settings.manualLinks.add("http://127.0.0.1:" + port + "/dl/android/apk");

        HelperOutput output = new HelperOutput(requestDir);
        DownloadOrchestrator orchestrator = new DownloadOrchestrator(
                request, output, requestDir, new Http(), settings);
        try {
            DownloadOrchestrator.Staged staged = orchestrator.resolve();
            assertNotNull(staged);
            assertEquals("apk", staged.archiveType);
            assertEquals(apk.length, staged.file.length());
        } finally {
            orchestrator.cleanup();
        }
    }

    @Test
    public void browserRetryOnlyTriggersForChallengeOrBrowserErrors() {
        assertTrue(DownloadOrchestrator.errorNeedsBrowser(
                new Http.StatusException(403, "https://example.test")));
        assertTrue(DownloadOrchestrator.errorNeedsBrowser(new IOException(
                "wrapped", new Http.StatusException(503, "https://example.test"))));
        assertTrue(DownloadOrchestrator.errorNeedsBrowser(
                new IOException("APKCube download needs browser verification")));
        assertTrue(DownloadOrchestrator.errorNeedsBrowser(
                new IOException("APKPure plain failed: Cloudflare challenge")));
        assertFalse(DownloadOrchestrator.errorNeedsBrowser(new IOException(
                "not found", new Http.StatusException(404, "https://example.test"))));
        assertFalse(DownloadOrchestrator.errorNeedsBrowser(
                new IOException("Downloaded file is not an APK or split archive")));
        assertFalse(DownloadOrchestrator.errorNeedsBrowser(
                new IOException("Uptodown SHA-256 mismatch")));
    }

    @Test
    public void manualLinkSourceDeliversFromRequestedUrlAndTriesNextOnFailure()
            throws Exception {
        final byte[] apk = fixtureApk();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/good.apk", exchange -> {
            exchange.sendResponseHeaders(200, apk.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(apk);
            }
        });
        server.createContext("/missing.apk", exchange -> {
            byte[] body = "missing".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(404, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        int port = server.getAddress().getPort();
        File requestDir = new File(workDir, "req");
        File outputDir = new File(requestDir, "output");
        assertTrue(outputDir.mkdirs());
        HelperRequest request = new HelperRequest(1, "manual-test",
                "Morphe Desktop", "2.8.0", "com.example.demo", "Demo", "#1",
                "1.2.3", new long[]{42}, -1L, 24,
                new String[0], new String[]{"arm64-v8a"}, "mobile", null,
                true, false, null, null, outputDir);

        HelperSettings settings = HelperSettings.defaults();
        settings.cacheEnabled = false;
        settings.browserVerification = false;
        settings.sourceOrder.clear();
        settings.sourceOrder.add(HelperSettings.SOURCE_MANUAL);
        settings.disabledSources.addAll(HelperSettings.ALL_SOURCES);
        settings.disabledSources.remove(HelperSettings.SOURCE_MANUAL);
        settings.manualLinks.add("http://127.0.0.1:" + port + "/missing.apk");
        settings.manualLinks.add("http://127.0.0.1:" + port + "/good.apk");

        HelperOutput output = new HelperOutput(requestDir);
        DownloadOrchestrator orchestrator = new DownloadOrchestrator(
                request, output, requestDir, new Http(), settings);
        try {
            DownloadOrchestrator.Staged staged = orchestrator.resolve();
            assertNotNull(staged);
            assertEquals("apk", staged.archiveType);
            File delivered = orchestrator.deliver(staged);
            assertTrue(delivered.isFile());
            assertTrue(delivered.getName().startsWith("com.example.demo-1.2.3."));
            assertEquals(apk.length, delivered.length());
        } finally {
            orchestrator.cleanup();
        }
    }
}
