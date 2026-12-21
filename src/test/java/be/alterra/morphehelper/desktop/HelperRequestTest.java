package be.alterra.morphehelper.desktop;

import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HelperRequestTest {

    @Test
    public void parsesDesktopProtocolRequest() throws Exception {
        File requestFile = File.createTempFile("request-", ".json");
        requestFile.deleteOnExit();
        String json = "{"
                + "\"protocolVersion\":1,"
                + "\"requestId\":\"abc-123\","
                + "\"caller\":{\"name\":\"Morphe Desktop\",\"version\":\"2.8.0\"},"
                + "\"packageName\":\"com.google.android.youtube\","
                + "\"appName\":\"YouTube\","
                + "\"appColor\":\"#FF0033\","
                + "\"versionName\":\"20.44.38\","
                + "\"versionCodes\":[1553923520,1553923264],"
                + "\"deviceVersionCode\":1553923520,"
                + "\"minSdk\":33,"
                + "\"compatibleVersionNames\":[\"20.43.40\"],"
                + "\"supportedAbis\":[\"arm64-v8a\",\"armeabi-v7a\"],"
                + "\"formFactor\":\"mobile\","
                + "\"allowSplitArchive\":true,"
                + "\"stockInstallRequired\":false,"
                + "\"webSearchUrl\":\"https://www.apkmirror.com/example/\","
                + "\"fallbackWebUrl\":\"https://duckduckgo.com/?q=youtube\","
                + "\"outputDir\":\"C:\\\\temp\\\\out\""
                + "}";
        Files.write(requestFile.toPath(), json.getBytes(StandardCharsets.UTF_8));

        HelperRequest request = HelperRequest.load(requestFile);
        assertEquals(1, request.protocolVersion);
        assertEquals("abc-123", request.requestId);
        assertEquals("Morphe Desktop", request.callerName);
        assertEquals("com.google.android.youtube", request.packageName);
        assertEquals("YouTube", request.appName);
        assertEquals("20.44.38", request.versionName);
        assertEquals(2, request.versionCodes.length);
        assertEquals(1553923520L, request.deviceVersionCode);
        assertEquals(33, request.minSdk);
        assertEquals("20.43.40", request.compatibleVersionNames[0]);
        assertEquals("arm64-v8a", request.preferredAbi());
        assertEquals("mobile", request.formFactor);
        assertTrue(request.allowSplitArchive);
        assertFalse(request.stockInstallRequired);
        assertFalse(request.prefersSplitArchive());
        assertEquals(1553923520L, request.validationCodes()[0]);
        assertEquals(1, request.validationCodes().length);
        assertEquals(new File("C:\\temp\\out"), request.outputDir);
    }

    @Test
    public void missingVersionNameMeansAnyVersion() throws Exception {
        File requestFile = File.createTempFile("request-", ".json");
        requestFile.deleteOnExit();
        String json = "{\"packageName\":\"com.example.app\",\"supportedAbis\":[],"
                + "\"allowSplitArchive\":false,\"outputDir\":\"/tmp/out\"}";
        Files.write(requestFile.toPath(), json.getBytes(StandardCharsets.UTF_8));
        HelperRequest request = HelperRequest.load(requestFile);
        assertFalse(request.isVersionNameRequested());
        assertEquals("any", request.versionOrAny());
        assertEquals("mobile", request.formFactor);
    }

    @Test
    public void parsesStringVersionCodesAndFileType() throws Exception {
        File requestFile = File.createTempFile("request-", ".json");
        requestFile.deleteOnExit();
        String json = "{\"packageName\":\"com.example.app\","
                + "\"versionName\":\"v1.2.3\",\"versionCodes\":[\"1203\",42],"
                + "\"fileType\":\"XAPK\",\"allowSplitArchive\":true,"
                + "\"outputDir\":\"/tmp/out\"}";
        Files.write(requestFile.toPath(), json.getBytes(StandardCharsets.UTF_8));
        HelperRequest request = HelperRequest.load(requestFile);
        assertEquals(2, request.versionCodes.length);
        assertEquals("xapk", request.fileType);
        assertTrue(request.prefersSplitArchive());
        assertFalse(request.acceptsPlainApk());
    }

    @Test
    public void compatibleFallbackRequestDropsBuildCodesAndOldVersion() throws Exception {
        File requestFile = File.createTempFile("request-", ".json");
        requestFile.deleteOnExit();
        String json = "{\"packageName\":\"com.example.demo\","
                + "\"versionName\":\"1.2.3\",\"versionCodes\":[42],"
                + "\"deviceVersionCode\":42,\"compatibleVersionNames\":[\"1.1.0\"],"
                + "\"allowSplitArchive\":true,\"outputDir\":\"/tmp/out\"}";
        Files.write(requestFile.toPath(), json.getBytes(StandardCharsets.UTF_8));
        HelperRequest request = HelperRequest.load(requestFile);
        HelperRequest fallback = request.withVersionFallback("1.1.0");
        assertEquals("1.1.0", fallback.versionName);
        assertEquals(0, fallback.versionCodes.length);
        assertEquals(0, fallback.validationCodes().length);
        assertEquals(0, fallback.compatibleVersionNames.length);
        assertEquals(request.packageName, fallback.packageName);
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsRequestWithoutOutputDir() throws Exception {
        File requestFile = File.createTempFile("request-", ".json");
        requestFile.deleteOnExit();
        JSONObject root = new JSONObject();
        root.put("packageName", "com.example.app");
        Files.write(requestFile.toPath(),
                root.toString().getBytes(StandardCharsets.UTF_8));
        HelperRequest.load(requestFile);
    }
}
