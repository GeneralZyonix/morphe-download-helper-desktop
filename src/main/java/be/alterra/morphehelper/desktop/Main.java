package be.alterra.morphehelper.desktop;

import java.io.File;

/** Entry point for the headless Morphe Desktop download helper. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        int code = run(args);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args) {
        try {
            if (args == null || args.length == 0) {
                System.setProperty("awt.useSystemAAFontSettings", "on");
                HelperSettings settings = HelperSettings.load();
                try {
                    Registration.registerRunningJar();
                } catch (Exception error) {
                    HelperFiles.log("Could not auto-register helper", error);
                }
                SettingsWindow.open(settings);
                return 0;
            }
            switch (args[0]) {
                case "--morphe-describe":
                    System.out.println(Registration.describeJson());
                    return 0;
                case "--morphe-request":
                    if (args.length < 2) {
                        HelperFiles.log("Missing request file path");
                        return 64;
                    }
                    return new RequestRunner().run(new File(args[1]));
                case "--register":
                    return register();
                case "--settings":
                    SettingsWindow.open(HelperSettings.load());
                    return 0;
                case "--screenshot":
                    if (args.length < 2) {
                        HelperFiles.log("Missing screenshot output path");
                        return 64;
                    }
                    System.setProperty("awt.useSystemAAFontSettings", "on");
                    if (args.length >= 4) {
                        int width = Integer.parseInt(args[2]);
                        int height = Integer.parseInt(args[3]);
                        SettingsWindow.renderScreenshot(new File(args[1]),
                                HelperSettings.load(), width, height);
                    } else {
                        SettingsWindow.renderScreenshot(new File(args[1]),
                                HelperSettings.load());
                    }
                    return 0;
                case "--version":
                    System.out.println(BuildInfo.version());
                    return 0;
                case "--help":
                case "-h":
                    printHelp();
                    return 0;
                default:
                    HelperFiles.log("Unknown argument: " + args[0]);
                    printHelp();
                    return 64;
            }
        } catch (Exception error) {
            HelperFiles.log("Fatal error", error);
            return 1;
        }
    }

    private static int register() {
        try {
            File file = Registration.registerRunningJar();
            System.out.println("Registered " + Registration.NAME
                    + " v" + BuildInfo.version());
            System.out.println("Registration: " + file.getAbsolutePath());
            System.out.println("Open Morphe Desktop and trust the helper when prompted"
                    + " (or click Rescan in Settings > System > APK download helpers).");
            return 0;
        } catch (Exception error) {
            HelperFiles.log("Registration failed", error);
            return 1;
        }
    }

    private static void printHelp() {
        System.out.println("Morphe Download Helper Desktop v" + BuildInfo.version());
        System.out.println();
        System.out.println("Usage:");
        System.out.println("  java -jar MorpheDownloadHelperDesktop-vX.jar");
        System.out.println("      Register this helper and open the settings window.");
        System.out.println("  java -jar MorpheDownloadHelperDesktop-vX.jar --register");
        System.out.println("      Register the helper without opening the window.");
        System.out.println("  java -jar MorpheDownloadHelperDesktop-vX.jar --morphe-describe");
        System.out.println("      Print the helper description for Morphe's Add helper dialog.");
        System.out.println("  java -jar MorpheDownloadHelperDesktop-vX.jar --morphe-request <request.json>");
        System.out.println("      Download one requested APK into its output folder.");
        System.out.println("  java -jar MorpheDownloadHelperDesktop-vX.jar --version");
        System.out.println("  java -jar MorpheDownloadHelperDesktop-vX.jar --help");
    }
}
