package be.alterra.morphehelper.desktop;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HelperSettingsTest {

    private String oldDataDir;

    @Before
    public void setUp() throws Exception {
        oldDataDir = System.getProperty("morphe.helper.dataDir");
        File temp = Files.createTempDirectory("morphe-settings-").toFile();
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
    public void defaultsHaveAllSourcesInOrder() {
        HelperSettings settings = HelperSettings.load();
        assertEquals(HelperSettings.ALL_SOURCES, settings.sourceOrder);
        assertEquals(HelperSettings.ALL_SOURCES, settings.enabledSources());
        assertTrue(settings.multiConnectionDownloads);
        assertEquals(4, settings.maxConnections);
        assertTrue(settings.browserVerification);
        assertTrue(settings.cacheEnabled);
        assertEquals(30, settings.cacheMaxAgeDays);
        assertEquals(1024, settings.cacheMaxSizeMb);
        assertEquals(ThemePalette.MODE_SYSTEM, settings.themeMode);
        assertEquals(ThemePalette.ACCENT_AURORA, settings.themeAccent);
        assertTrue(settings.themeTintSurfaces);
        assertFalse(settings.virusTotalEnabled);
        assertEquals("", settings.virusTotalApiKey);
        assertFalse(settings.virusTotalUploadUnknown);
        assertEquals("system", settings.uiLanguage);
        assertFalse(settings.hasVirusTotalKey());
    }

    @Test
    public void savesDisabledSourcesAndCustomOrder() throws Exception {
        HelperSettings settings = HelperSettings.load();
        settings.setSourceEnabled(HelperSettings.SOURCE_FDROID, false);
        settings.moveSource(HelperSettings.SOURCE_GITHUB, -1);
        settings.moveSource(HelperSettings.SOURCE_GITHUB, -1);
        settings.multiConnectionDownloads = false;
        settings.maxConnections = 7;
        settings.browserVerification = false;
        settings.cacheMaxAgeDays = 7;
        settings.cacheMaxSizeMb = 2048;
        settings.themeMode = ThemePalette.MODE_AMOLED;
        settings.themeAccent = ThemePalette.ACCENT_MINT;
        settings.themeSchemeHex = "#12ab34";
        settings.themeTintSurfaces = false;
        settings.virusTotalEnabled = true;
        settings.virusTotalApiKey = " key-123 ";
        settings.virusTotalUploadUnknown = true;
        settings.uiLanguage = "nl";
        settings.save();

        HelperSettings loaded = HelperSettings.load();
        assertFalse(loaded.isSourceEnabled(HelperSettings.SOURCE_FDROID));
        assertFalse(loaded.enabledSources().contains(HelperSettings.SOURCE_FDROID));
        assertEquals(HelperSettings.SOURCE_GITHUB,
                loaded.sourceOrder.get(loaded.sourceOrder.indexOf(HelperSettings.SOURCE_GITHUB)));
        assertTrue(loaded.sourceOrder.indexOf(HelperSettings.SOURCE_GITHUB)
                < HelperSettings.ALL_SOURCES.indexOf(HelperSettings.SOURCE_GITHUB));
        assertFalse(loaded.multiConnectionDownloads);
        assertEquals(7, loaded.maxConnections);
        assertFalse(loaded.browserVerification);
        assertEquals(7, loaded.cacheMaxAgeDays);
        assertEquals(2048, loaded.cacheMaxSizeMb);
        assertEquals(ThemePalette.MODE_AMOLED, loaded.themeMode);
        assertEquals(ThemePalette.ACCENT_MINT, loaded.themeAccent);
        assertEquals("#12AB34", loaded.themeSchemeHex);
        assertFalse(loaded.themeTintSurfaces);
        assertTrue(loaded.virusTotalEnabled);
        assertEquals("key-123", loaded.virusTotalApiKey);
        assertTrue(loaded.virusTotalUploadUnknown);
        assertEquals("nl", loaded.uiLanguage);
        assertTrue(loaded.virusTotalActive());
    }

    @Test
    public void normalizesLanguageAndVirusTotalInactiveWithoutKey() {
        HelperSettings settings = HelperSettings.defaults();
        assertEquals("system", HelperSettings.normalizeLanguage("xx"));
        assertEquals("es", HelperSettings.normalizeLanguage("ES"));
        settings.virusTotalEnabled = true;
        assertFalse(settings.virusTotalActive());
        settings.virusTotalApiKey = "abc";
        assertTrue(settings.virusTotalActive());
    }

    @Test
    public void clampsConnections() {
        assertEquals(2, HelperSettings.clampConnections(1));
        assertEquals(8, HelperSettings.clampConnections(99));
        assertEquals(5, HelperSettings.clampConnections(5));
    }
}
