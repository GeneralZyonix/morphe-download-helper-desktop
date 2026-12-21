package be.alterra.morphehelper.desktop;

/** Reads the version stamped into the jar manifest. */
final class BuildInfo {

    private static final String FALLBACK_VERSION = "0.2.0-dev";

    private BuildInfo() {
    }

    static String version() {
        String version = Main.class.getPackage() == null
                ? null : Main.class.getPackage().getImplementationVersion();
        return version == null || version.trim().isEmpty()
                ? FALLBACK_VERSION : version.trim();
    }
}
