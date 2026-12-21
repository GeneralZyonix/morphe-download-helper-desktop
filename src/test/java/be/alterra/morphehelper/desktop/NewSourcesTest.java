package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NewSourcesTest {

    @Test
    public void apkCubeFindsMatchingDownloadPage() {
        String html = "{\"href\":\"/youtube/com.google.android.youtube/download\"} "
                + "{\"href\":\"/other/com.example.other/download\"} "
                + "href=\"/apk-downloader?url=x\"";
        String link = ApkCubeResolver.findDownloadPage(html,
                "com.google.android.youtube");
        assertEquals("/youtube/com.google.android.youtube/download", link);
    }

    @Test
    public void apkCubeReturnsNullForNoMatchPage() {
        String html = "<html><body>Popular apps <a href=\"/apk-downloader\">Home</a>"
                + "</body></html>";
        assertEquals(null, ApkCubeResolver.findDownloadPage(html, "org.fdroid.fdroid"));
    }

    @Test
    public void apkPureParsesSearchAppAndVersionLinks() {
        String search = "<a href=\"https://apkpure.com/youtube-app/com.google.android.youtube\">"
                + "<a href=\"https://apkpure.com/search?q=other\">";
        assertEquals("https://apkpure.com/youtube-app/com.google.android.youtube",
                ApkPureResolver.findAppUrl(search, "com.google.android.youtube"));
        String versions = "<a href=\"https://apkpure.com/youtube-app/com.google.android.youtube/download/21.47.483\">"
                + "<a href=\"https://apkpure.com/youtube-app/com.google.android.youtube/download\">";
        assertEquals("https://apkpure.com/youtube-app/com.google.android.youtube/download/21.47.483",
                ApkPureResolver.chooseDownloadPage(versions,
                        "https://apkpure.com/youtube-app/com.google.android.youtube",
                        "21.47.483"));
        assertEquals("https://apkpure.com/youtube-app/com.google.android.youtube/download",
                ApkPureResolver.chooseDownloadPage(versions,
                        "https://apkpure.com/youtube-app/com.google.android.youtube",
                        null));
    }

    @Test
    public void apkPureParsesDirectDownloadLinks() {
        String html = "<a href=\"https://d.apkpure.com/b/XAPK/com.example.app?versionCode=42&amp;nc=arm64-v8a&amp;sv=34\">"
                + "<a href=\"https://d.apkpure.com/b/APK/com.example.app?version=latest\">"
                + "<a href=\"https://d.apkpure.com/b/XAPK/com.other.promo?version=latest\">"
                + "<a href=\"https://d.apkpure.com/b/APK/com.apkpure.aegon?version=latest\">";
        java.util.List<String> links = ApkPureResolver.findDirectDownloadLinks(
                html, "com.example.app");
        assertEquals(2, links.size());
        assertTrue(links.get(0).contains("com.example.app"));
        assertTrue(links.get(0).contains("XAPK"));
        assertTrue(links.get(0).contains("nc=arm64-v8a"));
        assertTrue(links.get(1).contains("/APK/com.example.app"));
        for (String link : links) {
            assertTrue(!link.contains("com.other.promo"));
            assertTrue(!link.contains("com.apkpure.aegon"));
        }
    }

    @Test
    public void githubTagMatchingHandlesCommonReleaseFormats() {
        assertTrue(GitHubReleaseResolver.matchesVersionTag("v1.2.3", "", "1.2.3"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("V1.2.3", "", "v1.2.3"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("release-1.2.3", "", "1.2.3"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("app-v1.2.3-beta", "", "1.2.3-beta"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("v1.2.3-release", "", "1.2.3"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("v1.2.3-android", "", "1.2.3"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("v1.0.0", "", "1.0"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("v32.1", "", "32.1"));
        assertTrue(GitHubReleaseResolver.matchesVersionTag("release", "App v2.4.1", "2.4.1"));
        assertTrue(!GitHubReleaseResolver.matchesVersionTag("v1.2.3-beta", "", "1.2.3"));
        assertTrue(!GitHubReleaseResolver.matchesVersionTag("v1.2.2", "", "1.2.3"));
        assertTrue(!GitHubReleaseResolver.matchesVersionTag("v1.2.3.4", "", "1.2.3"));
    }

    @Test
    public void aptoideSelectsVersionAndParsesGetApp() {
        String versions = "{\"list\":[{\"package\":\"com.termux\",\"file\":{\"vername\":\"0.101\",\"vercode\":101,\"md5sum\":\"aa\"}},"
                + "{\"package\":\"com.termux\",\"file\":{\"vername\":\"0.118.0\",\"vercode\":118,\"md5sum\":\"bb\"}},"
                + "{\"package\":\"com.other\",\"file\":{\"vername\":\"0.118.0\",\"vercode\":118}}]}";
        AptoideResolver.Info latest = AptoideResolver.selectVersion(
                versions, "com.termux", "0.118.0", -1);
        assertNotNull(latest);
        assertEquals(118L, latest.versionCode);
        assertEquals("0.118.0", latest.versionName);
        assertEquals("bb", latest.md5);
        AptoideResolver.Info byCode = AptoideResolver.selectVersion(
                versions, "com.termux", null, 101);
        assertNotNull(byCode);
        assertEquals(101L, byCode.versionCode);
        assertNull(AptoideResolver.selectVersion(versions, "com.termux", "9.9.9", -1));

        String getApp = "{\"nodes\":{\"meta\":{\"data\":{\"package\":\"com.termux\",\"file\":{\"vername\":\"0.118.0\",\"vercode\":118,\"md5sum\":\"bb\",\"path\":\"https://pool.apk.aptoide.com/x.apk\"}}}}}";
        try {
            AptoideResolver.Info app = AptoideResolver.parseGetApp(
                    getApp, "com.termux", "0.118.0", 118);
            assertNotNull(app);
            assertEquals("https://pool.apk.aptoide.com/x.apk", app.path);
            assertNull(AptoideResolver.parseGetApp(getApp, "com.termux", "1.0", -1));
        } catch (java.io.IOException error) {
            throw new AssertionError(error);
        }
    }

    @Test
    public void apptekaParsesSearchAppPageLinkAndOlderVersion() {
        String search = "<a href=\"/app/a7dr312574?from=search&amp;ret=x\">"
                + "<a href=\"/app/660r253878?from=search&amp;ret=y\">"
                + "<a href=\"/app/a7dr312574?from=search&amp;ret=z\">";
        java.util.List<String> ids = ApptekaResolver.findAppIds(search, 10);
        assertEquals(2, ids.size());
        assertEquals("a7dr312574", ids.get(0));
        assertEquals("660r253878", ids.get(1));

        String page = "{\\\"info\\\":{\\\"size\\\":1854156,\\\"sha1\\\":\\\"a7d0c2e10a364ee26ec019f740e0a96b97c9bbf4\\\","
                + "\\\"label\\\":\\\"TermuxLite\\\",\\\"package\\\":\\\"com.termux\\\","
                + "\\\"ver_name\\\":\\\"1.2.6\\\",\\\"ver_code\\\":1028,\\\"sdk_version\\\":24},"
                + "\\\"link\\\":\\\"https://appteka.store/download/312574/com.termux_1.2.6_1028.apk?e=1\\\\u0026s=abc\\\","
                + "\\\"versions\\\":[{\\\"app_id\\\":\\\"old1\\\",\\\"ver_name\\\":\\\"0.46\\\",\\\"ver_code\\\":46}]}";
        ApptekaResolver.AppInfo info = ApptekaResolver.parseAppPage(page, "a7dr312574");
        assertNotNull(info);
        assertEquals("com.termux", info.packageName);
        assertEquals("TermuxLite", info.label);
        assertEquals("1.2.6", info.versionName);
        assertEquals(1028L, info.versionCode);
        assertEquals(24, info.sdkVersion);
        assertEquals("a7d0c2e10a364ee26ec019f740e0a96b97c9bbf4", info.sha1);
        assertTrue(info.link.contains("&s=abc"));
        assertTrue(ApptekaResolver.matchesVersion("1.2.6", 1028, "1.2.6", -1));
        assertTrue(ApptekaResolver.matchesVersion("1.2.6", 1028, null, 1028));

        HelperRequest oldRequest = new HelperRequest(1, "id", "Morphe Desktop", "2.8.0",
                "com.termux", "TermuxLite", "#1", "0.46", new long[]{46}, -1L, -1,
                new String[0], new String[]{"arm64-v8a"}, "mobile", null, true, false,
                null, null, new java.io.File("unused"));
        assertEquals("old1", ApptekaResolver.findVersionAppId(page, oldRequest));
    }

    @Test
    public void apkPureClickFallbackScriptFiltersRequestedPackage() {
        String script = ApkPureResolver.clickFallbackScript("com.example.app", false);
        assertTrue(script.contains("var pkg=\"com.example.app\""));
        assertTrue(script.contains("decodeURIComponent"));
        assertTrue(script.contains("indexOf('/'+pkg)"));
        assertTrue(script.contains("'/APK/'"));
        String split = ApkPureResolver.clickFallbackScript("com.example.app", true);
        assertTrue(split.contains("'/XAPK/'"));
    }

    @Test
    public void githubSelectsArm64AssetForAbiOrder() {
        JSONObject release = new JSONObject();
        release.put("tag_name", "v2.0.3");
        JSONArray assets = new JSONArray();
        assets.put(new JSONObject()
                .put("name", "app-universal.apk")
                .put("browser_download_url", "https://github.com/x/y/releases/download/v2.0.3/app-universal.apk"));
        assets.put(new JSONObject()
                .put("name", "app-arm64-v8a.apk")
                .put("browser_download_url", "https://github.com/x/y/releases/download/v2.0.3/app-arm64-v8a.apk"));
        assets.put(new JSONObject()
                .put("name", "app-armeabi-v7a.apk")
                .put("browser_download_url", "https://github.com/x/y/releases/download/v2.0.3/app-armeabi-v7a.apk"));
        release.put("assets", assets);
        GitHubReleaseResolver.Candidate candidate =
                GitHubReleaseResolver.assetFor(release, "x/y", "apk",
                        new String[]{"arm64-v8a", "armeabi-v7a"}, "",
                        ReleaseRepo.Kind.GITHUB, true);
        assertNotNull(candidate);
        assertEquals("app-arm64-v8a.apk", candidate.assetName);
        assertTrue(candidate.assetUrl.endsWith("app-arm64-v8a.apk"));
    }
}
