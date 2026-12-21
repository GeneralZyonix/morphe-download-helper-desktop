package be.alterra.morphehelper.desktop;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SourceHealthAndLogTest {

    private String oldDataDir;

    @Before
    public void setUp() throws Exception {
        Messages.configure("en");
        oldDataDir = System.getProperty("morphe.helper.dataDir");
        File temp = Files.createTempDirectory("morphe-health-").toFile();
        temp.deleteOnExit();
        System.setProperty("morphe.helper.dataDir", temp.getAbsolutePath());
    }

    @After
    public void tearDown() {
        if (oldDataDir == null) {
            System.clearProperty("morphe.helper.dataDir");
        } else {
            System.setProperty("morphe.helper.dataDir", oldDataDir);
        }
    }

    @Test
    public void recordsSourceHealthAndResets() {
        SourceHealth.recordSuccess(HelperSettings.SOURCE_FDROID, 123);
        SourceHealth.recordFailure(HelperSettings.SOURCE_FDROID, "temporary error", 45);
        SourceHealth.Entry entry = SourceHealth.snapshot().get(HelperSettings.SOURCE_FDROID);
        assertEquals(2, entry.attempts);
        assertEquals(1, entry.successes);
        assertEquals(1, entry.failures);
        assertEquals("temporary error", entry.lastError);
        assertEquals(45, entry.lastDurationMs);
        assertTrue(SourceHealth.summary(entry).contains("1 ok"));
        assertTrue(SourceHealth.summary(entry).contains("temporary error"));

        SourceHealth.reset();
        assertTrue(SourceHealth.snapshot().isEmpty());
        assertEquals("Not used yet", SourceHealth.summary(null));
    }

    @Test
    public void logWritesReadsAndClears() {
        HelperFiles.clearLog();
        HelperFiles.log("hello log line");
        String text = HelperFiles.readLog();
        assertTrue(text.contains("hello log line"));
        assertTrue(HelperFiles.logFile().isFile());

        HelperFiles.clearLog();
        assertEquals("", HelperFiles.readLog());
        assertFalse(HelperFiles.logFile().isFile());
    }

    @Test
    public void settingsBackupRoundTrips() throws Exception {
        HelperSettings original = HelperSettings.defaults();
        original.themeMode = ThemePalette.MODE_LIGHT;
        original.themeAccent = ThemePalette.ACCENT_ROSE;
        original.setSourceEnabled(HelperSettings.SOURCE_GITHUB, false);
        original.maxConnections = 6;
        original.cacheMaxSizeMb = 512;
        HelperSettings parsed = HelperSettings.parse(original.toJson());
        assertEquals(ThemePalette.MODE_LIGHT, parsed.themeMode);
        assertEquals(ThemePalette.ACCENT_ROSE, parsed.themeAccent);
        assertFalse(parsed.isSourceEnabled(HelperSettings.SOURCE_GITHUB));
        assertEquals(6, parsed.maxConnections);
        assertEquals(512, parsed.cacheMaxSizeMb);
    }
}
