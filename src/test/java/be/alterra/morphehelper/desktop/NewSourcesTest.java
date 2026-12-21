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
