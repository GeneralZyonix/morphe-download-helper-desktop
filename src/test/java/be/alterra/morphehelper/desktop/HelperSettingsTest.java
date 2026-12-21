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
        assertTrue(settings.manualLinks.isEmpty());
        assertEquals("", settings.githubToken);
        assertTrue(settings.githubPinnedRepos.isEmpty());
        assertFalse(settings.hasGithubToken());
        assertEquals("", settings.installDir);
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
        settings.manualLinks.add("https://example.test/app.apk");
        settings.githubToken = "ghp_test_token";
        settings.githubPinnedRepos.add("owner/repo");
        settings.installDir = " C:\\Custom\\MorpheHelper ";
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
        assertEquals(1, loaded.manualLinks.size());
        assertEquals("https://example.test/app.apk", loaded.manualLinks.get(0));
        assertEquals("ghp_test_token", loaded.githubToken);
        assertTrue(loaded.hasGithubToken());
        assertEquals("owner/repo", loaded.githubPinnedRepos.get(0));
        assertEquals("C:\\Custom\\MorpheHelper", loaded.installDir);
    }

    @Test
    public void installDirIsReplacedAndResetWithDefaults() {
        HelperSettings settings = HelperSettings.defaults();
        settings.installDir = "C:\\Custom\\MorpheHelper";
        HelperSettings imported = HelperSettings.defaults();
        imported.installDir = "/opt/morphe-helper";
        settings.replaceWith(imported);
        assertEquals("/opt/morphe-helper", settings.installDir);
        settings.resetToDefaults();
        assertEquals("", settings.installDir);
    }

    @Test
    public void parsesManualLinksAndPinnedReposAndDropsInvalidLines() {
        java.util.List<String> links = HelperSettings.parseManualLinks(
                " https://example.test/a.apk \nftp://bad/a.apk\n//cdn.test/b.xapk\nhttps://example.test/a.apk\n");
        assertEquals(2, links.size());
        assertEquals("https://example.test/a.apk", links.get(0));
        assertEquals("https://cdn.test/b.xapk", links.get(1));
        java.util.List<String> repos = HelperSettings.parsePinnedRepos(
                "owner/repo\nhttps://github.com/foo/bar\nnot a repo\nhttps://gitlab.com/x/y\nowner/repo\n");
        assertEquals(2, repos.size());
        assertEquals("owner/repo", repos.get(0));
        assertEquals("foo/bar", repos.get(1));
    }

    @Test
    public void newSourcesAreInDefaultsAndDisplayNamesExist() {
        assertTrue(HelperSettings.ALL_SOURCES.contains(HelperSettings.SOURCE_MANUAL));
        assertTrue(HelperSettings.ALL_SOURCES.contains(HelperSettings.SOURCE_APTOIDE));
        assertTrue(HelperSettings.ALL_SOURCES.contains(HelperSettings.SOURCE_APPTEKA));
        for (String source : HelperSettings.ALL_SOURCES) {
            assertFalse(HelperSettings.displayName(source).isEmpty());
            assertFalse(HelperSettings.description(source).isEmpty());
        }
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
