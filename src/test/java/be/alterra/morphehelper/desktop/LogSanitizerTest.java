package be.alterra.morphehelper.desktop;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LogSanitizerTest {

    @Test
    public void redactsSecretsButKeepsUsefulParameters() {
        String url = "https://example.com/app?versionCode=123&token=secret123"
                + "&nc=arm64-v8a&X-Amz-Signature=abcdef";
        String clean = LogSanitizer.sanitize(url);
        assertTrue(clean.contains("versionCode=123"));
        assertTrue(clean.contains("nc=arm64-v8a"));
        assertFalse(clean.contains("secret123"));
        assertFalse(clean.contains("abcdef"));
        assertTrue(clean.contains("token=<redacted>"));
        assertTrue(clean.contains("X-Amz-Signature=<redacted>"));
    }

    @Test
    public void redactsUserHomeAndAuthorizationHeaders() {
        String home = System.getProperty("user.home");
        String text = "file=" + home + "\\AppData\\Roaming\\file.json "
                + "Authorization: Bearer abc.def";
        String clean = LogSanitizer.sanitize(text);
        assertFalse(clean.contains(home));
        assertTrue(clean.contains("<HOME>"));
        assertTrue(clean.contains("Authorization: <redacted>"));
        assertFalse(clean.contains("abc.def"));
    }
}
