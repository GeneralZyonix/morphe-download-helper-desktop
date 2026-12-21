package be.alterra.morphehelper.desktop;

import java.text.MessageFormat;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/** Small ResourceBundle-backed localization helper for the desktop UI. */
final class Messages {

    static final List<String> LANGUAGES = Arrays.asList("system", "en", "nl", "de", "fr", "es");
    private static final List<String> SUPPORTED = Arrays.asList("en", "nl", "de", "fr", "es");

    private static ResourceBundle bundle = load("en");
    private static String setting = "system";
    private static String resolved = "en";

    private Messages() {
    }

    private static ResourceBundle load(String code) {
        String language = SUPPORTED.contains(code) ? code : "en";
        Locale locale = "en".equals(language) ? Locale.ROOT : new Locale(language);
        return ResourceBundle.getBundle("i18n.messages", locale,
                Messages.class.getClassLoader());
    }

    static synchronized void configure(String languageSetting) {
        setting = HelperSettings.normalizeLanguage(languageSetting);
        String code = resolve(setting);
        if (!code.equals(resolved) || bundle == null) {
            bundle = load(code);
            resolved = code;
        }
    }

    static String resolve(String languageSetting) {
        String normalized = HelperSettings.normalizeLanguage(languageSetting);
        if (!"system".equals(normalized)) {
            return normalized;
        }
        Locale locale = Locale.getDefault();
        String language = locale == null ? "" : locale.getLanguage().toLowerCase(Locale.US);
        return SUPPORTED.contains(language) ? language : "en";
    }

    static synchronized String currentSetting() {
        return setting;
    }

    static synchronized String currentLanguage() {
        return resolved;
    }

    static String t(String key, Object... args) {
        ResourceBundle current;
        synchronized (Messages.class) {
            current = bundle;
        }
        String pattern;
        try {
            pattern = current.getString(key);
        } catch (MissingResourceException | NullPointerException error) {
            try {
                pattern = ResourceBundle.getBundle("i18n.messages", Locale.ROOT)
                        .getString(key);
            } catch (MissingResourceException missing) {
                return key;
            }
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        String result = pattern;
        for (int i = 0; i < args.length; i++) {
            result = result.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return result;
    }

    static String languageLabel(String code) {
        switch (HelperSettings.normalizeLanguage(code)) {
            case "en":
                return "English";
            case "nl":
                return "Nederlands";
            case "de":
                return "Deutsch";
            case "fr":
                return "Français";
            case "es":
                return "Español";
            case "system":
            default:
                return t("mode.system") + " (" + Locale.getDefault().getDisplayLanguage(Locale.getDefault()) + ")";
        }
    }
}
