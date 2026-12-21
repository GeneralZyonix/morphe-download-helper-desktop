package be.alterra.morphehelper.desktop;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ApkValidatorTest {

    private static byte[] fixtureApk() throws Exception {
        try (InputStream input = ApkValidatorTest.class.getResourceAsStream(
                "/fixtures/example.bin")) {
            if (input == null) {
                throw new IllegalStateException("Missing fixture");
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private static File writeTemp(byte[] bytes, String suffix) throws Exception {
        File file = File.createTempFile("morphe-apk-", suffix);
        file.deleteOnExit();
        Files.write(file.toPath(), bytes);
        return file;
    }

    private static File writeXapk(byte[] baseApk) throws Exception {
        File file = File.createTempFile("morphe-split-", ".part");
        file.deleteOnExit();
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file.toPath()))) {
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(("{\"package_name\":\"com.example.demo\","
                    + "\"version_name\":\"1.2.3\",\"version_code\":42,"
                    + "\"min_sdk_version\":24}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("base.apk"));
            zip.write(baseApk);
            zip.closeEntry();
        }
        return file;
    }

    private static HelperRequest request(String pkg, String version, long[] codes,
                                         boolean allowSplit, String fileType) {
        return request(pkg, version, codes, allowSplit, fileType, -1);
    }

    private static HelperRequest request(String pkg, String version, long[] codes,
                                         boolean allowSplit, String fileType,
                                         int minSdk) {
        return new HelperRequest(1, "id", "Morphe Desktop", "2.8.0",
                pkg, "Demo", "#123456", version, codes, -1L, minSdk,
                new String[0], new String[]{"arm64-v8a"}, "mobile",
                fileType, allowSplit, false,
                null, null, new File("unused"));
    }

    @Test
    public void acceptsMatchingApk() throws Exception {
        File apk = writeTemp(fixtureApk(), ".part");
        ApkValidator.Result result = ApkValidator.validate(apk,
                request("com.example.demo", "1.2.3", new long[]{42}, true, null));
        assertEquals("apk", result.archiveType);
        assertEquals("com.example.demo", result.metadata.packageName);
        assertEquals(42L, result.metadata.versionCode);
        assertEquals(24, result.metadata.minSdk);
    }

    @Test
    public void acceptsVersionWithLeadingV() throws Exception {
        File apk = writeTemp(fixtureApk(), ".part");
        ApkValidator.Result result = ApkValidator.validate(apk,
                request("com.example.demo", "v1.2.3", new long[]{42}, true, null));
        assertEquals("apk", result.archiveType);
    }

    @Test
    public void rejectsWrongPackageVersionAndBuild() throws Exception {
        File apk = writeTemp(fixtureApk(), ".part");
        try {
            ApkValidator.validate(apk,
                    request("com.example.other", "1.2.3", new long[]{42}, true, null));
            fail("wrong package accepted");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("com.example.demo"));
        }
        try {
            ApkValidator.validate(apk,
                    request("com.example.demo", "9.9.9", new long[]{42}, true, null));
            fail("wrong version accepted");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("9.9.9"));
        }
        try {
            ApkValidator.validate(apk,
                    request("com.example.demo", "1.2.3", new long[]{43}, true, null));
            fail("wrong build accepted");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("43"));
        }
    }

    @Test
    public void splitArchiveRespectsAllowSplitArchive() throws Exception {
        byte[] base = fixtureApk();
        File xapk = writeXapk(base);
        ApkValidator.Result result = ApkValidator.validate(xapk,
                request("com.example.demo", "1.2.3", new long[]{42}, true, null));
        assertEquals("xapk", result.archiveType);
        assertEquals("com.example.demo", result.metadata.packageName);
        assertEquals(42L, result.metadata.versionCode);

        try {
            ApkValidator.validate(xapk,
                    request("com.example.demo", "1.2.3", new long[]{42}, false, null));
            fail("split accepted when disallowed");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("plain APK"));
        }
    }

    @Test
    public void rejectsApkRequiringNewerSdkThanRequestedMinimum() throws Exception {
        File apk = writeTemp(fixtureApk(), ".part");
        // Fixture has minSdkVersion 24.
        ApkValidator.validate(apk,
                request("com.example.demo", "1.2.3", new long[]{42}, true, null, 24));
        try {
            ApkValidator.validate(apk,
                    request("com.example.demo", "1.2.3", new long[]{42}, true, null, 23));
            fail("APK with too-new minSdk accepted");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("SDK 24"));
        }
    }

    @Test
    public void splitRequestRejectsPlainApk() throws Exception {
        File apk = writeTemp(fixtureApk(), ".part");
        try {
            ApkValidator.validate(apk,
                    request("com.example.demo", "1.2.3", new long[]{42}, true, "xapk"));
            fail("plain accepted for split request");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("split archive"));
        }
    }

    @Test
    public void rejectsNonArchive() throws Exception {
        File junk = writeTemp("<html>not an apk</html>".getBytes(), ".part");
        assertFalse(ArchiveInspector.isAllowedExtension(
                ArchiveInspector.detect(junk)));
        assertEquals(null, ArchiveInspector.detect(junk));
    }
}
