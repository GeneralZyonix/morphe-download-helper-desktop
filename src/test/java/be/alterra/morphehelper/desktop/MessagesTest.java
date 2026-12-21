package be.alterra.morphehelper.desktop;

import org.junit.After;
import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MessagesTest {

    private final Locale oldLocale = Locale.getDefault();

    @After
    public void tearDown() {
        Locale.setDefault(oldLocale);
        Messages.configure("en");
    }

    private Properties load(String name) throws Exception {
        Properties properties = new Properties();
        try (InputStream input = MessagesTest.class.getResourceAsStream("/i18n/" + name)) {
            assertTrue("missing bundle " + name, input != null);
            try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        }
        return properties;
    }

    @Test
    public void allLanguageBundlesHaveSameKeysAndPlaceholders() throws Exception {
        Properties base = load("messages.properties");
        List<String> languages = new ArrayList<>();
        languages.add("nl");
        languages.add("de");
        languages.add("fr");
        languages.add("es");
        for (String language : languages) {
            Properties translated = load("messages_" + language + ".properties");
            for (String key : base.stringPropertyNames()) {
                String expected = base.getProperty(key);
                String actual = translated.getProperty(key);
                assertTrue(language + " missing key " + key, actual != null);
                assertFalse(language + " empty key " + key, actual.trim().isEmpty());
                for (int i = 0; i < 4; i++) {
                    String token = "{" + i + "}";
                    if (expected.contains(token)) {
                        assertTrue(language + " " + key + " missing " + token,
                                actual.contains(token));
                    }
                }
            }
        }
    }

    @Test
    public void configuresDutchAndUpdatesSourcesThemesAndDialogs() {
        Locale.setDefault(Locale.US);
        Messages.configure("nl");
        assertEquals("nl", Messages.currentLanguage());
        assertEquals("Instellingen opslaan", Messages.t("action.save"));
        assertEquals("Algemene instellingen", Messages.t("action.general"));
        assertEquals("Bronstatus\u2026", Messages.t("menu.sourceStatus"));
        assertEquals(HelperSettings.displayName(HelperSettings.SOURCE_FDROID), "F-Droid");
        assertFalse(HelperSettings.description(HelperSettings.SOURCE_APKMIRROR).isEmpty());
        assertEquals("Donker", ThemePalette.modeLabel(ThemePalette.MODE_DARK));
        assertEquals("Goud", ThemePalette.accentLabel(ThemePalette.ACCENT_GOLD));
        assertEquals("Nog niet gebruikt", Messages.t("source.status.notUsed"));
    }

    @Test
    public void configuresGermanFrenchSpanishAndFallsBack() {
        Locale.setDefault(Locale.US);
        Messages.configure("de");
        assertEquals("Einstellungen speichern", Messages.t("action.save"));
        assertEquals("Dunkel", ThemePalette.modeLabel(ThemePalette.MODE_DARK));
        Messages.configure("fr");
        assertEquals("Enregistrer les réglages", Messages.t("action.save"));
        assertEquals("Sombre", ThemePalette.modeLabel(ThemePalette.MODE_DARK));
        Messages.configure("es");
        assertEquals("Guardar ajustes", Messages.t("action.save"));
        assertEquals("Oscuro", ThemePalette.modeLabel(ThemePalette.MODE_DARK));
        Messages.configure("system");
        assertEquals("en", Messages.resolve("system"));
        Messages.configure("unknown");
        assertEquals("system", Messages.currentSetting());
        assertEquals("Save settings", Messages.t("action.save"));
        assertEquals("Save settings", Messages.t("action.save"));
        assertTrue(Messages.languageLabel("nl").contains("Nederlands"));
    }

    @Test
    public void formatsPlaceholdersWithoutMessageFormatQuirks() {
        Messages.configure("en");
        assertEquals("Could not save: disk full",
                Messages.t("status.saveFailed", "disk full"));
        Messages.configure("en");
        assertEquals("1 file  \u00b7  4 MB", Messages.t("cache.stats.one", 1, "4 MB"));
        assertEquals("Morphe Download Helper", Messages.t("app.title"));
        assertEquals("Home", Messages.t("nav.home"));
        assertEquals("Sources", Messages.t("nav.sources"));
        assertEquals("Downloads", Messages.t("nav.downloads"));
        assertEquals("Settings", Messages.t("nav.settings"));
        assertEquals("Installation", Messages.t("settings.install.title"));
        assertEquals("Use default", Messages.t("install.defaultFolder"));
        assertEquals("Developed by", Messages.t("about.developer"));
        assertEquals("About & links", Messages.t("settings.about.title"));
        assertEquals("Check for updates\u2026", Messages.t("install.checkUpdates"));
    }
}
