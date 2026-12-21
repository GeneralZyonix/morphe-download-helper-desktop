package be.alterra.morphehelper.desktop;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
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
