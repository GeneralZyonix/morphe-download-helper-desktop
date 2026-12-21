package be.alterra.morphehelper.desktop;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class DeveloperLinksTest {

    @Test
    public void communityLinksPointToTheExpectedPages() {
        assertTrue(DeveloperLinks.DEVELOPER_GITHUB
                .equals("https://github.com/GeneralZyonix"));
        assertTrue(DeveloperLinks.DESKTOP_GITHUB
                .equals("https://github.com/GeneralZyonix/morphe-download-helper-desktop"));
        assertTrue(DeveloperLinks.ANDROID_GITHUB
                .equals("https://github.com/GeneralZyonix/morphe-download-helper"));
        assertTrue(DeveloperLinks.REDDIT
                .startsWith("https://www.reddit.com/r/MorpheApp/comments/"));
    }
}
