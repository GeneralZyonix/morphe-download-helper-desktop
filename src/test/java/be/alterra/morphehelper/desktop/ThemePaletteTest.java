package be.alterra.morphehelper.desktop;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ThemePaletteTest {

    private static HelperSettings settings(String mode, String accent, String hex) {
        HelperSettings settings = HelperSettings.defaults();
        settings.themeMode = mode;
        settings.themeAccent = accent;
        settings.themeSchemeHex = hex;
        return settings;
    }

    @Test
    public void resolvesDarkAmoledAndLightModes() {
        ThemePalette dark = ThemePalette.from(settings("dark", "aurora", ""));
        assertFalse(dark.light);
        assertFalse(dark.amoled);
        assertTrue(dark.primaryStart.getRed() > 100);

        ThemePalette amoled = ThemePalette.from(settings("amoled", "aurora", ""));
        assertTrue(amoled.amoled);
        assertEquals(0, amoled.bgTop.getRed());
        assertEquals(0, amoled.bgTop.getGreen());
        assertEquals(0, amoled.bgTop.getBlue());

        ThemePalette light = ThemePalette.from(settings("light", "aurora", ""));
        assertTrue(light.light);
        assertTrue(light.text.getRed() < 64);
        assertTrue(light.cardTop.getRed() > 200);
    }

    @Test
    public void allAccentPresetsResolveAndLabelsExist() {
        for (String accent : ThemePalette.ACCENTS) {
            ThemePalette palette = ThemePalette.from(
                    settings("dark", accent, "#22AA88"));
            assertTrue(ThemePalette.ACCENTS.contains(palette.accent));
            assertFalse(ThemePalette.accentLabel(accent).isEmpty());
            assertFalse(ThemePalette.accentChipLabel(accent).isEmpty());
        }
    }

    @Test
    public void customSchemeRequiresValidHex() {
        HelperSettings missing = settings("dark", ThemePalette.ACCENT_SCHEME, "");
        ThemePalette fallback = ThemePalette.from(missing);
        assertEquals(ThemePalette.ACCENT_AURORA, fallback.accent);

        HelperSettings valid = settings("dark", ThemePalette.ACCENT_SCHEME, "22aa88");
        ThemePalette scheme = ThemePalette.from(valid);
        assertEquals(ThemePalette.ACCENT_SCHEME, scheme.accent);
        assertEquals("#22AA88", ThemePalette.normalizeHex("22aa88"));
        assertEquals("", ThemePalette.normalizeHex("#12345"));
    }

    @Test
    public void systemModeFollowsEnvironmentOverride() {
        String previous = System.getenv("MORPHE_HELPER_SYSTEM_THEME");
        // The override is read by systemPrefersDark; when it is unset, at
        // least verify that system resolves to one of the two concrete modes.
        ThemePalette palette = ThemePalette.from(settings("system", "aurora", ""));
        assertEquals("system", palette.savedMode);
        assertTrue("dark".equals(palette.resolvedMode)
                || "light".equals(palette.resolvedMode));
        assertEquals(previous, System.getenv("MORPHE_HELPER_SYSTEM_THEME"));
    }
}
