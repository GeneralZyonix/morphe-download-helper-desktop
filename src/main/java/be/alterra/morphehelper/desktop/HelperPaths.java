package be.alterra.morphehelper.desktop;

import java.io.File;

/** Per-user data folder for the desktop helper (browser profile, future cache/settings). */
final class HelperPaths {

    private HelperPaths() {
    }

    static File dataDir() {
        String override = System.getProperty("morphe.helper.dataDir");
        if (override == null || override.trim().isEmpty()) {
            override = System.getenv("MORPHE_HELPER_DATA_DIR");
        }
        if (override != null && !override.trim().isEmpty()) {
            return new File(override.trim());
        }
        String home = System.getProperty("user.home", "");
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            if (appData == null || appData.trim().isEmpty()) {
                appData = new File(home, "AppData/Roaming").getAbsolutePath();
            }
            return new File(appData, "MorpheDownloadHelperDesktop");
        }
        if (os.contains("mac")) {
            return new File(home,
                    "Library/Application Support/MorpheDownloadHelperDesktop");
        }
        String config = System.getenv("XDG_CONFIG_HOME");
        if (config == null || config.trim().isEmpty()) {
            config = new File(home, ".config").getAbsolutePath();
        }
        return new File(config, "morphe-download-helper-desktop");
    }

    static File browserProfileDir() {
        return new File(dataDir(), "browser-profile");
    }
}
