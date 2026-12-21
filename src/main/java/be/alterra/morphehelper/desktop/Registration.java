package be.alterra.morphehelper.desktop;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.security.CodeSource;

/**
 * Morphe Desktop download-helper protocol v1 registration.
 *
 * <p>The helper registers itself by writing {@code <id>.json} into the
 * per-user Morphe download-helpers folder. When Morphe adds a helper picked by
 * hand it runs the file with {@code --morphe-describe} and reads the same JSON
 * from standard output (launch may be omitted there).</p>
 */
final class Registration {

    static final int PROTOCOL_VERSION = 1;
    static final String ID = "be.alterra.morphehelper.desktop";
    static final String NAME = "Morphe Download Helper Desktop";
    static final String AUTHOR = "GeneralZyonix";
    static final String WEBSITE =
            "https://github.com/GeneralZyonix/morphe-download-helper-desktop";

    private Registration() {
    }

    /** Platform-specific helpers folder, matching Morphe Desktop. */
    static File helpersDirectory() {
        String override = System.getProperty("morphe.helper.helpersDir");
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
            return new File(appData, "Morphe/download-helpers");
        }
        if (os.contains("mac")) {
            return new File(home, "Library/Application Support/Morphe/download-helpers");
        }
        String config = System.getenv("XDG_CONFIG_HOME");
        if (config == null || config.trim().isEmpty()) {
            config = new File(home, ".config").getAbsolutePath();
        }
        return new File(config, "morphe/download-helpers");
    }

    static File registrationFile() {
        return new File(helpersDirectory(), ID + ".json");
    }

    static JSONObject buildJson(File jar, boolean includeLaunch) {
        return buildJson(jar, includeLaunch, BuildInfo.version());
    }

    static JSONObject buildJson(File jar, boolean includeLaunch, String version) {
        JSONObject root = new JSONObject();
        root.put("protocolVersion", PROTOCOL_VERSION);
        root.put("id", ID);
        root.put("name", NAME);
        root.put("version", version == null || version.trim().isEmpty()
                ? BuildInfo.version() : version.trim());
        root.put("author", AUTHOR);
        root.put("website", WEBSITE);
        if (includeLaunch && jar != null) {
            JSONObject launch = new JSONObject();
            launch.put("type", "jar");
            launch.put("path", jar.getAbsolutePath());
            root.put("launch", launch);
        }
        return root;
    }

    /** JSON printed for {@code --morphe-describe}. */
    static String describeJson() {
        return buildJson(null, false).toString(2);
    }

    /** Absolute path of the jar currently running, or null in tests/classes. */
    static File runningJar() {
        try {
            String override = System.getProperty("morphe.helper.jar");
            if (override != null && !override.trim().isEmpty()) {
                File file = new File(override.trim()).getAbsoluteFile();
                if (file.isFile()) {
                    return file;
                }
            }
            CodeSource source = Registration.class.getProtectionDomain().getCodeSource();
            if (source == null || source.getLocation() == null) {
                return null;
            }
            URL location = source.getLocation();
            File file = new File(location.toURI()).getAbsoluteFile();
            return file.isFile() && file.getName().toLowerCase().endsWith(".jar")
                    ? file : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    static File registerRunningJar() throws IOException {
        File jar = runningJar();
        if (jar == null) {
            throw new IOException(
                    "Cannot locate the running jar. Run the packaged "
                            + "MorpheDownloadHelperDesktop jar file.");
        }
        return writeRegistration(jar, BuildInfo.version());
    }

    /** Writes a registration pointing at the supplied installed jar. */
    static File writeRegistration(File jar, String version) throws IOException {
        if (jar == null || !jar.isFile()) {
            throw new IOException("Cannot register a missing helper jar");
        }
        JSONObject json = buildJson(jar, true, version);
        File target = registrationFile();
        HelperFiles.writeStringAtomic(target, json.toString(2));
        HelperFiles.log("Registered " + NAME + " v" + json.optString("version")
                + " with Morphe Desktop");
        HelperFiles.log("Registration file: " + target.getAbsolutePath());
        return target;
    }

    static boolean isValidRegistration(JSONObject json) {
        if (json == null) {
            return false;
        }
        return json.optInt("protocolVersion", 0) >= 1
                && ID.equals(json.optString("id", ""))
                && !json.optString("name", "").trim().isEmpty()
                && !json.optString("version", "").trim().isEmpty();
    }

    static boolean isHttpsUrl(String value) {
        try {
            URI uri = value == null ? null : new URI(value);
            return uri != null && "https".equalsIgnoreCase(uri.getScheme());
        } catch (URISyntaxException ignored) {
            return false;
        }
    }
}
