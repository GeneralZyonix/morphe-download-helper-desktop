package be.alterra.morphehelper.desktop;

import java.awt.Color;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Desktop equivalent of the Android helper's ThemeManager palette. */
final class ThemePalette {

    static final String MODE_DARK = "dark";
    static final String MODE_AMOLED = "amoled";
    static final String MODE_LIGHT = "light";
    static final String MODE_SYSTEM = "system";

    static final String ACCENT_MORPHE = "morphe";
    static final String ACCENT_AURORA = "aurora";
    static final String ACCENT_MINT = "mint";
    static final String ACCENT_FOREST = "forest";
    static final String ACCENT_GOLD = "gold";
    static final String ACCENT_SUNSET = "sunset";
    static final String ACCENT_ROSE = "rose";
    static final String ACCENT_BERRY = "berry";
    static final String ACCENT_ICE = "ice";
    static final String ACCENT_OCEAN = "ocean";
    static final String ACCENT_MONO = "mono";
    static final String ACCENT_MATERIAL = "material";
    static final String ACCENT_SCHEME = "scheme";

    static final List<String> MODES = Arrays.asList(
            MODE_DARK, MODE_AMOLED, MODE_LIGHT, MODE_SYSTEM);
    static final List<String> ACCENTS = Arrays.asList(
            ACCENT_MORPHE, ACCENT_AURORA, ACCENT_MINT, ACCENT_FOREST,
            ACCENT_GOLD, ACCENT_SUNSET, ACCENT_ROSE, ACCENT_BERRY,
            ACCENT_ICE, ACCENT_OCEAN, ACCENT_MONO, ACCENT_MATERIAL,
            ACCENT_SCHEME);

    final String savedMode;
    final String resolvedMode;
    final String accent;
    final boolean amoled;
    final boolean light;

    final Color bgTop;
    final Color bgBottom;
    final Color cardTop;
    final Color cardBottom;
    final Color border;
    final Color primaryStart;
    final Color primaryEnd;
    final Color onPrimary;
    final Color accentText;
    final Color switchThumb;
    final Color secondary;
    final Color secondaryBorder;
    final Color row;
    final Color text;
    final Color muted;
    final Color footer;
    final Color green;
    final Color red;
    final Color warnTitle;
    final Color warnText;
    final Color warnBg;
    final Color warnBorder;
    final Color headerTop;
    final Color headerBottom;
    final Color disabledText;

    private ThemePalette(String savedMode, String resolvedMode, String accent,
                         boolean amoled, boolean light,
                         Color bgTop, Color bgBottom, Color cardTop, Color cardBottom,
                         Color border, Color primaryStart, Color primaryEnd,
                         Color onPrimary, Color accentText, Color switchThumb,
                         Color secondary, Color secondaryBorder,
                         Color text, Color muted, Color footer,
                         Color green, Color red,
                         Color warnTitle, Color warnText, Color warnBg, Color warnBorder) {
        this.savedMode = savedMode;
        this.resolvedMode = resolvedMode;
        this.accent = accent;
        this.amoled = amoled;
        this.light = light;
        this.bgTop = bgTop;
        this.bgBottom = bgBottom;
        this.cardTop = cardTop;
        this.cardBottom = cardBottom;
        this.border = border;
        this.primaryStart = primaryStart;
        this.primaryEnd = primaryEnd;
        this.onPrimary = onPrimary;
        this.accentText = accentText;
        this.switchThumb = switchThumb;
        this.secondary = secondary;
        this.secondaryBorder = secondaryBorder;
        this.row = light ? mix(cardTop, primaryStart, 0.05) : mix(cardTop, text, 0.055);
        this.text = text;
        this.muted = muted;
        this.footer = footer;
        this.green = green;
        this.red = red;
        this.warnTitle = warnTitle;
        this.warnText = warnText;
        this.warnBg = warnBg;
        this.warnBorder = warnBorder;
        this.headerTop = mix(bgTop, primaryStart, light ? 0.05 : 0.12);
        this.headerBottom = mix(bgBottom, primaryStart, light ? 0.12 : 0.34);
        this.disabledText = mix(muted, bgTop, 0.45);
    }

    static ThemePalette from(HelperSettings settings) {
        String savedMode = normalizeMode(settings.themeMode);
        String resolved = MODE_SYSTEM.equals(savedMode)
                ? (systemPrefersDark() ? MODE_DARK : MODE_LIGHT) : savedMode;
        boolean amoled = MODE_AMOLED.equals(resolved);
        boolean light = MODE_LIGHT.equals(resolved);
        String accent = normalizeAccent(settings.themeAccent, settings.themeSchemeHex);
        String hex = settings.themeSchemeHex == null ? "" : settings.themeSchemeHex;
        Color start = accentStart(accent, hex);
        Color end = accentEnd(accent, start);
        float tintStrength = ACCENT_SCHEME.equals(accent) ? 1f : 0.82f;
        float textTint = ACCENT_SCHEME.equals(accent) ? 1f : 0.55f;
        float accentSaturation = toHsl(start)[1];
        float surfaceChroma = ACCENT_MONO.equals(accent)
                ? 0.05f : 0.25f + 0.75f * accentSaturation;
        boolean tintSurfaces = ACCENT_SCHEME.equals(accent) || settings.themeTintSurfaces;

        Color bgTop;
        Color bgBottom;
        Color cardTop;
        Color cardBottom;
        Color border;
        Color secondary;
        Color secondaryBorder;
        Color text;
        Color muted;
        Color footer;
        Color green;
        Color red;
        Color warnTitle;
        Color warnText;
        Color warnBg;
        Color warnBorder;

        if (light) {
            bgTop = parse("#F5F7FB");
            bgBottom = parse("#E9EEF8");
            cardTop = Color.WHITE;
            cardBottom = parse("#F8FAFC");
            border = parse("#E2E8F0");
            secondary = parse("#EEF2F7");
            secondaryBorder = parse("#CBD5E1");
            text = parse("#0F172A");
            muted = parse("#64748B");
            footer = parse("#94A3B8");
            green = parse("#047857");
            red = parse("#DC2626");
            warnTitle = parse("#B45309");
            warnText = parse("#92400E");
            warnBg = parse("#FFFBEB");
            warnBorder = parse("#FDE68A");
            if (tintSurfaces) {
                float hue = toHsl(start)[0];
                bgTop = fromHsl(hue, 0.55f * tintStrength * surfaceChroma, 0.84f);
                bgBottom = fromHsl(hue, 0.62f * tintStrength * surfaceChroma, 0.78f);
                cardTop = fromHsl(hue, 0.38f * tintStrength * surfaceChroma, 0.95f);
                cardBottom = fromHsl(hue, 0.45f * tintStrength * surfaceChroma, 0.91f);
                border = fromHsl(hue, 0.50f * tintStrength * surfaceChroma, 0.68f);
                secondary = fromHsl(hue, 0.45f * tintStrength * surfaceChroma, 0.84f);
                secondaryBorder = fromHsl(hue, 0.40f * tintStrength * surfaceChroma, 0.68f);
                text = fromHsl(hue, 0.32f * textTint * surfaceChroma, 0.08f);
                muted = fromHsl(hue, 0.14f * textTint * surfaceChroma, 0.32f);
                footer = fromHsl(hue, 0.12f * textTint * surfaceChroma, 0.46f);
            }
        } else {
            bgTop = amoled ? Color.BLACK : parse("#0B1220");
            bgBottom = amoled ? Color.BLACK : parse("#0F172A");
            cardTop = amoled ? parse("#0A0A0A") : parse("#111827");
            cardBottom = amoled ? parse("#080808") : parse("#0F172A");
            border = amoled ? parse("#1F1F1F") : parse("#1F2937");
            secondary = amoled ? parse("#121212") : parse("#1F2937");
            secondaryBorder = amoled ? parse("#2A2A2A") : parse("#334155");
            text = parse("#F8FAFC");
            muted = parse("#94A3B8");
            footer = parse("#64748B");
            green = parse("#34D399");
            red = parse("#F87171");
            warnTitle = parse("#FBBF24");
            warnText = parse("#FDE68A");
            warnBg = parse("#1C1917");
            warnBorder = parse("#78350F");
            if (tintSurfaces && !amoled) {
                float hue = toHsl(start)[0];
                bgTop = fromHsl(hue, 0.30f * tintStrength * surfaceChroma, 0.04f);
                bgBottom = fromHsl(hue, 0.34f * tintStrength * surfaceChroma, 0.06f);
                cardTop = fromHsl(hue, 0.26f * tintStrength * surfaceChroma, 0.09f);
                cardBottom = fromHsl(hue, 0.30f * tintStrength * surfaceChroma, 0.075f);
                border = fromHsl(hue, 0.22f * tintStrength * surfaceChroma, 0.20f);
                secondary = fromHsl(hue, 0.24f * tintStrength * surfaceChroma, 0.14f);
                secondaryBorder = fromHsl(hue, 0.20f * tintStrength * surfaceChroma, 0.27f);
                text = fromHsl(hue, 0.15f * textTint * surfaceChroma, 0.98f);
                muted = fromHsl(hue, 0.14f * textTint * surfaceChroma, 0.74f);
                footer = fromHsl(hue, 0.12f * textTint * surfaceChroma, 0.56f);
            }
        }
        border = accentBorder(accent, start, light, amoled);
        Color accentText = light ? readableAccentText(start) : soften(start, end);
        Color switchThumb = light && relativeLuminance(start) > 0.60
                ? onAccent(start, end) : start;
        return new ThemePalette(savedMode, resolved, accent, amoled, light,
                bgTop, bgBottom, cardTop, cardBottom, border,
                start, end, onAccent(start, end), accentText, switchThumb,
                secondary, secondaryBorder, text, muted, footer,
                green, red, warnTitle, warnText, warnBg, warnBorder);
    }

    static String normalizeMode(String value) {
        String mode = value == null ? "" : value.trim().toLowerCase(Locale.US);
        return MODES.contains(mode) ? mode : MODE_SYSTEM;
    }

    static String normalizeAccent(String value, String schemeHex) {
        String accent = value == null ? "" : value.trim().toLowerCase(Locale.US);
        if ("custom".equals(accent)) {
            accent = ACCENT_SCHEME;
        }
        if (!ACCENTS.contains(accent)) {
            return ACCENT_AURORA;
        }
        if (ACCENT_SCHEME.equals(accent) && normalizeHex(schemeHex).isEmpty()) {
            return ACCENT_AURORA;
        }
        return accent;
    }

    static String normalizeHex(String value) {
        if (value == null) {
            return "";
        }
        String hex = value.trim().toUpperCase(Locale.US);
        if (!hex.startsWith("#")) {
            hex = "#" + hex;
        }
        return hex.matches("#[0-9A-F]{6}") ? hex : "";
    }

    static String modeLabel(String mode) {
        switch (normalizeMode(mode)) {
            case MODE_AMOLED:
                return Messages.t("mode.amoled");
            case MODE_LIGHT:
                return Messages.t("mode.light");
            case MODE_SYSTEM:
                return Messages.t("mode.system");
            case MODE_DARK:
            default:
                return Messages.t("mode.dark");
        }
    }

    static String accentLabel(String accent) {
        switch (accent == null ? "" : accent) {
            case ACCENT_AURORA:
                return Messages.t("accent.aurora");
            case ACCENT_MINT:
                return Messages.t("accent.mint");
            case ACCENT_FOREST:
                return Messages.t("accent.forest");
            case ACCENT_GOLD:
                return Messages.t("accent.gold");
            case ACCENT_SUNSET:
                return Messages.t("accent.sunset");
            case ACCENT_ROSE:
                return Messages.t("accent.rose");
            case ACCENT_BERRY:
                return Messages.t("accent.berry");
            case ACCENT_ICE:
                return Messages.t("accent.ice");
            case ACCENT_OCEAN:
                return Messages.t("accent.ocean");
            case ACCENT_MONO:
                return Messages.t("accent.mono");
            case ACCENT_MATERIAL:
                return Messages.t("accent.material");
            case ACCENT_SCHEME:
                return Messages.t("accent.scheme");
            case ACCENT_MORPHE:
            default:
                return Messages.t("accent.original");
        }
    }

    static String accentChipLabel(String accent) {
        if (ACCENT_MATERIAL.equals(accent)) {
            return Messages.t("accent.materialChip");
        }
        if (ACCENT_SCHEME.equals(accent)) {
            return Messages.t("accent.schemeChip");
        }
        return accentLabel(accent);
    }

    static Color accentStartColor(String accent, String schemeHex) {
        return accentStart(accent, schemeHex == null ? "" : schemeHex);
    }

    static Color accentEndColor(String accent, String schemeHex) {
        Color start = accentStart(accent, schemeHex == null ? "" : schemeHex);
        return accentEnd(accent, start);
    }

    private static Color accentStart(String accent, String schemeHex) {
        if (ACCENT_SCHEME.equals(accent)) {
            String hex = normalizeHex(schemeHex);
            return parse(hex.isEmpty() ? "#6366F1" : hex);
        }
        switch (accent) {
            case ACCENT_AURORA:
                return parse("#8B5CF6");
            case ACCENT_MINT:
                return parse("#34D399");
            case ACCENT_FOREST:
                return parse("#22C55E");
            case ACCENT_GOLD:
                return parse("#F59E0B");
            case ACCENT_SUNSET:
                return parse("#FB923C");
            case ACCENT_ROSE:
                return parse("#F472B6");
            case ACCENT_BERRY:
                return parse("#A855F7");
            case ACCENT_ICE:
                return parse("#60A5FA");
            case ACCENT_OCEAN:
                return parse("#0EA5E9");
            case ACCENT_MONO:
                return parse("#E2E8F0");
            case ACCENT_MATERIAL:
                return parse("#8B5CF6");
            case ACCENT_MORPHE:
            default:
                return parse("#6366F1");
        }
    }

    private static Color accentEnd(String accent, Color start) {
        switch (accent) {
            case ACCENT_AURORA:
                return parse("#22D3EE");
            case ACCENT_MINT:
                return parse("#14B8A6");
            case ACCENT_FOREST:
                return parse("#15803D");
            case ACCENT_GOLD:
                return parse("#FCD34D");
            case ACCENT_SUNSET:
                return parse("#F43F5E");
            case ACCENT_ROSE:
                return parse("#E11D48");
            case ACCENT_BERRY:
                return parse("#EC4899");
            case ACCENT_ICE:
                return parse("#38BDF8");
            case ACCENT_OCEAN:
                return parse("#2563EB");
            case ACCENT_MONO:
                return parse("#94A3B8");
            case ACCENT_MATERIAL:
                return parse("#22D3EE");
            case ACCENT_SCHEME:
                return schemeSecondary(start);
            case ACCENT_MORPHE:
            default:
                return parse("#4F46E5");
        }
    }

    private static Color accentBorder(String accent, Color color,
                                      boolean light, boolean amoled) {
        float[] hsl = toHsl(color);
        float chroma = ACCENT_MONO.equals(accent)
                ? 0.05f : 0.25f + 0.75f * hsl[1];
        if (light) {
            return fromHsl(hsl[0], 0.42f * chroma, 0.74f);
        }
        return fromHsl(hsl[0], (amoled ? 0.18f : 0.30f) * chroma,
                amoled ? 0.25f : 0.28f);
    }

    private static Color schemeSecondary(Color base) {
        float[] hsl = toHsl(base);
        float hue = (hsl[0] + 38f) % 360f;
        float saturation = Math.max(0.20f, Math.min(0.85f, hsl[1] + 0.08f));
        float lightness = Math.max(0.18f, Math.min(0.82f,
                hsl[2] + (hsl[2] < 0.55f ? 0.12f : -0.08f)));
        return fromHsl(hue, saturation, lightness);
    }

    private static Color onAccent(Color start, Color end) {
        double luminance = Math.max(relativeLuminance(start), relativeLuminance(end));
        return luminance > 0.30 ? Color.BLACK : Color.WHITE;
    }

    private static Color soften(Color start, Color end) {
        int red = (start.getRed() + end.getRed()) / 2;
        int green = (start.getGreen() + end.getGreen()) / 2;
        int blue = (start.getBlue() + end.getBlue()) / 2;
        return new Color(lighten(red), lighten(green), lighten(blue));
    }

    private static int lighten(int value) {
        return (int) (value + (255 - value) * 0.42);
    }

    private static Color readableAccentText(Color color) {
        Color result = color;
        int guard = 0;
        while (relativeLuminance(result) > 0.18 && guard++ < 10) {
            result = darken(result, 0.18);
        }
        return result;
    }

    private static Color darken(Color color, double amount) {
        double factor = Math.max(0, 1 - amount);
        return new Color((int) (color.getRed() * factor),
                (int) (color.getGreen() * factor),
                (int) (color.getBlue() * factor));
    }

    private static double relativeLuminance(Color color) {
        double r = channel(color.getRed());
        double g = channel(color.getGreen());
        double b = channel(color.getBlue());
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double channel(int value) {
        double c = value / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    static Color mix(Color first, Color second, double secondWeight) {
        double w = Math.max(0, Math.min(1, secondWeight));
        double firstWeight = 1 - w;
        return new Color(
                (int) Math.round(first.getRed() * firstWeight + second.getRed() * w),
                (int) Math.round(first.getGreen() * firstWeight + second.getGreen() * w),
                (int) Math.round(first.getBlue() * firstWeight + second.getBlue() * w));
    }

    static Color alpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    /** Text/icon colour with good contrast on a solid accent-filled control. */
    static Color contrastText(Color background) {
        double luminance = (0.299 * background.getRed()
                + 0.587 * background.getGreen()
                + 0.114 * background.getBlue()) / 255.0;
        return luminance > 0.58 ? new Color(0x06170F) : Color.WHITE;
    }

    private static Color parse(String hex) {
        return Color.decode(hex);
    }

    private static float[] toHsl(Color color) {
        float red = color.getRed() / 255f;
        float green = color.getGreen() / 255f;
        float blue = color.getBlue() / 255f;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float lightness = (max + min) / 2f;
        float hue = 0f;
        float saturation = 0f;
        float delta = max - min;
        if (delta != 0f) {
            saturation = lightness > 0.5f
                    ? delta / (2f - max - min) : delta / (max + min);
            if (max == red) {
                hue = (green - blue) / delta + (green < blue ? 6f : 0f);
            } else if (max == green) {
                hue = (blue - red) / delta + 2f;
            } else {
                hue = (red - green) / delta + 4f;
            }
            hue *= 60f;
        }
        return new float[]{hue, saturation, lightness};
    }

    private static Color fromHsl(float hue, float saturation, float lightness) {
        float h = ((hue % 360f) + 360f) % 360f;
        float s = Math.max(0f, Math.min(1f, saturation));
        float l = Math.max(0f, Math.min(1f, lightness));
        float chroma = (1f - Math.abs(2f * l - 1f)) * s;
        float x = chroma * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = l - chroma / 2f;
        float red;
        float green;
        float blue;
        if (h < 60f) {
            red = chroma; green = x; blue = 0f;
        } else if (h < 120f) {
            red = x; green = chroma; blue = 0f;
        } else if (h < 180f) {
            red = 0f; green = chroma; blue = x;
        } else if (h < 240f) {
            red = 0f; green = x; blue = chroma;
        } else if (h < 300f) {
            red = x; green = 0f; blue = chroma;
        } else {
            red = chroma; green = 0f; blue = x;
        }
        return new Color(channel255(red + m), channel255(green + m), channel255(blue + m));
    }

    private static int channel255(float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255f)));
    }

    private static volatile Boolean cachedSystemDark;

    static boolean systemPrefersDark() {
        String override = System.getenv("MORPHE_HELPER_SYSTEM_THEME");
        if (override != null) {
            String lower = override.trim().toLowerCase(Locale.US);
            if ("light".equals(lower)) {
                return false;
            }
            if ("dark".equals(lower)) {
                return true;
            }
        }
        Boolean cached = cachedSystemDark;
        if (cached != null) {
            return cached;
        }
        boolean dark = detectSystemDark();
        cachedSystemDark = dark;
        return dark;
    }

    private static boolean detectSystemDark() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.US);
        try {
            if (os.contains("win")) {
                Process process = new ProcessBuilder("reg", "query",
                        "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                        "/v", "AppsUseLightTheme")
                        .redirectErrorStream(true).start();
                String output = readProcess(process);
                if (process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    String lower = output.toLowerCase(Locale.US);
                    return lower.contains("0x0");
                }
            } else if (os.contains("mac")) {
                Process process = new ProcessBuilder("defaults", "read", "-g",
                        "AppleInterfaceStyle").redirectErrorStream(true).start();
                String output = readProcess(process);
                if (process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    return output.toLowerCase(Locale.US).contains("dark");
                }
                return false;
            } else {
                Process process = new ProcessBuilder("gsettings", "get",
                        "org.gnome.desktop.interface", "color-scheme")
                        .redirectErrorStream(true).start();
                String output = readProcess(process);
                if (process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    return output.toLowerCase(Locale.US).contains("prefer-dark");
                }
                String gtk = System.getenv("GTK_THEME");
                return gtk != null && gtk.toLowerCase(Locale.US).contains("dark");
            }
        } catch (Exception ignored) {
        }
        return true;
    }

    private static String readProcess(Process process) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
            }
            return output.toString();
        } catch (Exception ignored) {
            return "";
        }
    }
}
