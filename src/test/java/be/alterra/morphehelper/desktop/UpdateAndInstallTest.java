package be.alterra.morphehelper.desktop;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import okhttp3.OkHttpClient;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class UpdateAndInstallTest {

    private String oldDataDir;
    private String oldInstallDir;
    private String oldHelpersDir;
    private String oldDesktopDir;
    private HttpServer server;
    private String baseUrl;
    private File workDir;

    @Before
    public void setUp() throws Exception {
        oldDataDir = System.getProperty("morphe.helper.dataDir");
        oldInstallDir = System.getProperty("morphe.helper.installDir");
        oldHelpersDir = System.getProperty("morphe.helper.helpersDir");
        oldDesktopDir = System.getProperty("morphe.helper.desktopDir");
        workDir = Files.createTempDirectory("morphe-update-test-").toFile();
        workDir.deleteOnExit();
        System.setProperty("morphe.helper.dataDir", new File(workDir, "data").getAbsolutePath());
        System.setProperty("morphe.helper.installDir", new File(workDir, "install").getAbsolutePath());
        System.setProperty("morphe.helper.helpersDir", new File(workDir, "helpers").getAbsolutePath());
        System.setProperty("morphe.helper.desktopDir", new File(workDir, "desktop").getAbsolutePath());
    }

    @After
    public void tearDown() {
        restore("morphe.helper.dataDir", oldDataDir);
        restore("morphe.helper.installDir", oldInstallDir);
        restore("morphe.helper.helpersDir", oldHelpersDir);
        restore("morphe.helper.desktopDir", oldDesktopDir);
        if (server != null) {
            server.stop(0);
        }
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    @Test
    public void installsJarLaunchersAndRegistration() throws Exception {
        File source = new File(workDir, "source.jar");
        byte[] content = "fake helper jar v2".getBytes(StandardCharsets.UTF_8);
        Files.write(source.toPath(), content);

        File installed = AppInstaller.installJar(source, "v0.2.0", true, false);

        assertEquals(new File(workDir, "install/MorpheDownloadHelperDesktop-v0.2.0.jar")
                .getAbsoluteFile(), installed.getAbsoluteFile());
        assertArrayEquals(content, Files.readAllBytes(installed.toPath()));
        File bat = new File(installed.getParentFile(), DesktopShortcut.WINDOWS_LAUNCHER);
        File command = new File(installed.getParentFile(), DesktopShortcut.MAC_LAUNCHER);
        File shell = new File(installed.getParentFile(), DesktopShortcut.LINUX_LAUNCHER);
        assertTrue(bat.isFile());
        assertTrue(command.isFile());
        assertTrue(shell.isFile());
        String batText = new String(Files.readAllBytes(bat.toPath()), StandardCharsets.UTF_8);
        assertTrue(batText.contains("MorpheDownloadHelperDesktop*.jar"));
        String shText = new String(Files.readAllBytes(shell.toPath()), StandardCharsets.UTF_8);
        assertTrue(shText.startsWith("#!/bin/sh"));
        assertTrue(shText.contains("exec java -Dawt.useSystemAAFontSettings=lcd"
                + " -Dswing.aatext=true -Dsun.java2d.uiScale.enabled=true"
                + " -jar \"$JAR\" \"$@\""));

        File registration = new File(workDir, "helpers/be.alterra.morphehelper.desktop.json");
        assertTrue(registration.isFile());
        JSONObject json = new JSONObject(new String(
                Files.readAllBytes(registration.toPath()), StandardCharsets.UTF_8));
        assertEquals("0.2.0", json.optString("version"));
        assertEquals(installed.getAbsolutePath(),
                json.optJSONObject("launch").optString("path"));
    }

    @Test
    public void installsJarIntoConfiguredCustomFolder() throws Exception {
        File source = new File(workDir, "source.jar");
        byte[] content = "custom folder helper jar".getBytes(StandardCharsets.UTF_8);
        Files.write(source.toPath(), content);
        HelperSettings settings = HelperSettings.defaults();
        File customDir = new File(workDir, "custom-install");
        settings.installDir = customDir.getAbsolutePath();

        File installed = AppInstaller.installJar(source, "0.2.0", true, false, settings);

        assertEquals(new File(customDir, "MorpheDownloadHelperDesktop-v0.2.0.jar")
                .getAbsoluteFile(), installed.getAbsoluteFile());
        assertArrayEquals(content, Files.readAllBytes(installed.toPath()));
        assertTrue(new File(customDir, DesktopShortcut.WINDOWS_LAUNCHER).isFile());
        assertTrue(new File(customDir, DesktopShortcut.MAC_LAUNCHER).isFile());
        assertTrue(new File(customDir, DesktopShortcut.LINUX_LAUNCHER).isFile());
        File registration = new File(workDir, "helpers/be.alterra.morphehelper.desktop.json");
        JSONObject json = new JSONObject(new String(
                Files.readAllBytes(registration.toPath()), StandardCharsets.UTF_8));
        assertEquals(installed.getAbsolutePath(),
                json.optJSONObject("launch").optString("path"));

        assertEquals(customDir.getAbsoluteFile(),
                AppInstaller.resolveInstallDir(settings).getAbsoluteFile());
        settings.installDir = "";
        assertEquals(new File(workDir, "install").getAbsoluteFile(),
                AppInstaller.resolveInstallDir(settings).getAbsoluteFile());
    }

    @Test
    public void installingSameFileDoesNotDestructivelyCopy() throws Exception {
        File source = new File(workDir, "source.jar");
        Files.write(source.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        File first = AppInstaller.installJar(source, "0.3.0", false, false);
        File second = AppInstaller.installJar(first, "0.3.0", false, false);
        assertEquals(first.getCanonicalPath(), second.getCanonicalPath());
        assertEquals(3, second.length());
    }

    @Test
    public void versionComparisonHandlesReleasesPrereleasesAndVPrefix() {
        assertTrue(UpdateChecker.compareVersions("0.2.0", "0.1.0") > 0);
        assertTrue(UpdateChecker.compareVersions("v0.2.0", "0.2.0") == 0);
        assertTrue(UpdateChecker.compareVersions("0.1.10", "0.1.9") > 0);
        assertTrue(UpdateChecker.compareVersions("0.1.0", "0.1.0-dev") > 0);
        assertTrue(UpdateChecker.compareVersions("0.1.0-dev", "0.1.0") < 0);
        assertTrue(UpdateChecker.compareVersions("0.1.0", "0.1") == 0);
    }

    @Test
    public void parsesChecksumFileWithBinaryMarkerAndPaths() {
        String hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String sums = hash.toUpperCase(Locale.US) + " *dist/MorpheDownloadHelperDesktop-v1.0.0.jar\n"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff  other.zip\n";
        assertEquals(hash, UpdateChecker.checksumFor(sums,
                "MorpheDownloadHelperDesktop-v1.0.0.jar"));
        assertNull(UpdateChecker.checksumFor(sums, "missing.jar"));
    }

    private void startReleaseServer(byte[] jarBytes, String checksumText,
                                    boolean noRelease) throws Exception {
        String sha = sha256(jarBytes);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        final String base = baseUrl;
        server.createContext("/repos/GeneralZyonix/morphe-download-helper-desktop/releases/latest",
                exchange -> {
                    if (noRelease) {
                        sendBytes(exchange, 404, "{}".getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                    String json = "{\"tag_name\":\"v0.2.0\",\"html_url\":\"https://example.test/r\","
                            + "\"assets\":["
                            + "{\"name\":\"MorpheDownloadHelperDesktop-v0.2.0.jar\","
                            + "\"browser_download_url\":\"" + base + "/download/helper.jar\"},"
                            + "{\"name\":\"MorpheDownloadHelperDesktop-v0.2.0-package.zip\","
                            + "\"browser_download_url\":\"" + base + "/download/package.zip\"},"
                            + "{\"name\":\"SHA256SUMS.txt\","
                            + "\"browser_download_url\":\"" + base + "/download/SHA256SUMS.txt\"}"
                            + "]}";
                    sendBytes(exchange, 200, json.getBytes(StandardCharsets.UTF_8));
                });
        server.createContext("/download/helper.jar", exchange ->
                sendBytes(exchange, 200, jarBytes));
        server.createContext("/download/SHA256SUMS.txt", exchange ->
                sendBytes(exchange, 200, checksumText.getBytes(StandardCharsets.UTF_8)));
        server.start();
    }

    private static void sendBytes(HttpExchange exchange, int code, byte[] bytes)
            throws IOException {
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static String sha256(byte[] bytes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        StringBuilder out = new StringBuilder();
        for (byte b : digest.digest(bytes)) {
            out.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return out.toString();
    }

    private UpdateChecker checker() {
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build();
        return new UpdateChecker(baseUrl, client);
    }

    @Test
    public void checksReleaseAndDownloadsVerifiedJar() throws Exception {
        byte[] jarBytes = "updated helper jar bytes".getBytes(StandardCharsets.UTF_8);
        String sha = sha256(jarBytes);
        String sums = sha + "  MorpheDownloadHelperDesktop-v0.2.0.jar\n";
        startReleaseServer(jarBytes, sums, false);

        UpdateChecker.Release release = checker().checkLatest();
        assertNotNull(release);
        assertEquals("0.2.0", release.version);
        assertEquals("v0.2.0", release.tag);
        assertEquals("MorpheDownloadHelperDesktop-v0.2.0.jar", release.jarName);
        assertEquals("MorpheDownloadHelperDesktop-v0.2.0-package.zip", release.packageName);
        assertTrue(UpdateChecker.compareVersions(release.version, "0.1.0") > 0);

        AtomicInteger progressCalls = new AtomicInteger();
        File downloaded = checker().downloadAndVerify(release,
                new File(workDir, "updates"),
                (done, total) -> progressCalls.incrementAndGet());
        assertArrayEquals(jarBytes, Files.readAllBytes(downloaded.toPath()));
        assertTrue(progressCalls.get() > 0);
    }

    @Test
    public void rejectsUpdateWithMismatchedChecksum() throws Exception {
        byte[] jarBytes = "updated helper jar bytes".getBytes(StandardCharsets.UTF_8);
        String wrong = "0000000000000000000000000000000000000000000000000000000000000000";
        startReleaseServer(jarBytes, wrong + "  MorpheDownloadHelperDesktop-v0.2.0.jar\n", false);
        UpdateChecker.Release release = checker().checkLatest();
        try {
            checker().downloadAndVerify(release, new File(workDir, "updates"), null);
            fail("expected checksum mismatch");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("checksum mismatch"));
        }
        assertFalse(new File(workDir, "updates/MorpheDownloadHelperDesktop-v0.2.0.jar").exists());
    }

    @Test
    public void noPublishedReleaseReturnsNull() throws Exception {
        startReleaseServer(new byte[0], "", true);
        assertNull(checker().checkLatest());
    }

    @Test
    public void missingChecksumEntryIsRejected() throws Exception {
        byte[] jarBytes = "updated helper jar bytes".getBytes(StandardCharsets.UTF_8);
        startReleaseServer(jarBytes,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa  other.zip\n",
                false);
        UpdateChecker.Release release = checker().checkLatest();
        try {
            checker().downloadAndVerify(release, new File(workDir, "updates"), null);
            fail("expected missing checksum error");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("no entry"));
        }
    }
}
