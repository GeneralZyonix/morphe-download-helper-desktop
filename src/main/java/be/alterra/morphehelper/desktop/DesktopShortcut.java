package be.alterra.morphehelper.desktop;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Creates a clickable desktop shortcut for the packaged helper jar. */
final class DesktopShortcut {

    private DesktopShortcut() {
    }

    static File desktopDirectory() {
        String override = System.getProperty("morphe.helper.desktopDir");
        if (override != null && !override.trim().isEmpty()) {
            return new File(override.trim());
        }
        String home = System.getProperty("user.home", "");
        return new File(home, "Desktop");
    }

    static final String WINDOWS_LAUNCHER = "Start-Morphe-Download-Helper.bat";
    static final String MAC_LAUNCHER = "Start-Morphe-Download-Helper.command";
    static final String LINUX_LAUNCHER = "start-morphe-download-helper.sh";

    static File create() throws IOException {
        File jar = Registration.runningJar();
        if (jar == null) {
            throw new IOException("Run the packaged helper jar to create a desktop shortcut.");
        }
        return createForJar(jar);
    }

    /** Creates a desktop shortcut for the supplied packaged helper jar. */
    static File createForJar(File jar) throws IOException {
        if (jar == null || !jar.isFile()) {
            throw new IOException("Run the packaged helper jar to create a desktop shortcut.");
        }
        File desktop = desktopDirectory();
        if (!desktop.isDirectory() && !desktop.mkdirs()) {
            throw new IOException("Could not find or create the Desktop folder");
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.US);
        if (os.contains("win")) {
            return createWindowsShortcut(desktop, jar);
        }
        if (os.contains("mac")) {
            return createMacShortcut(desktop, jar);
        }
        return createLinuxShortcut(desktop, jar);
    }

    private static File createWindowsShortcut(File desktop, File jar)
            throws IOException {
        File javaHome = new File(System.getProperty("java.home", ""));
        File javaw = new File(javaHome, "bin/javaw.exe");
        File java = new File(javaHome, "bin/java.exe");
        File javaExe = javaw.isFile() ? javaw : (java.isFile() ? java : null);
        String target = javaExe != null ? javaExe.getAbsolutePath() : "javaw.exe";

        File icon = extractResource("/icon.ico",
                new File(HelperPaths.dataDir(), "icon.ico"));
        if (icon == null) {
            icon = extractResource("/icon.png",
                    new File(HelperPaths.dataDir(), "icon.png"));
        }
        File link = new File(desktop, "Morphe Download Helper.lnk");
        File launcher = new File(jar.getParentFile(), WINDOWS_LAUNCHER);
        String targetPath;
        String arguments;
        if (launcher.isFile()) {
            targetPath = launcher.getAbsolutePath();
            arguments = "";
        } else {
            targetPath = target;
            arguments = "-Dawt.useSystemAAFontSettings=lcd -Dswing.aatext=true"
                    + " -Dsun.java2d.uiScale.enabled=true -jar \""
                    + jar.getAbsolutePath() + "\"";
        }
        String script = "$ErrorActionPreference='Stop';"
                + "$ws=New-Object -ComObject WScript.Shell;"
                + "$sc=$ws.CreateShortcut(" + psQuote(link.getAbsolutePath()) + ");"
                + "$sc.TargetPath=" + psQuote(targetPath) + ";"
                + "$sc.Arguments=" + psQuote(arguments) + ";"
                + "$sc.WorkingDirectory=" + psQuote(
                jar.getParentFile().getAbsolutePath()) + ";"
                + (icon != null
                ? "$sc.IconLocation=" + psQuote(icon.getAbsolutePath() + ",0") + ";"
                : "")
                + "$sc.Description=" + psQuote("Morphe Download Helper Desktop") + ";"
                + "$sc.Save();";
        ProcessBuilder builder = new ProcessBuilder("powershell.exe",
                "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-Command", script);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
            }
        }
        try {
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("Desktop shortcut creation timed out");
            }
            if (process.exitValue() != 0 || !link.isFile()) {
                throw new IOException("Could not create desktop shortcut"
                        + (output.length() == 0 ? "" : ": " + output.toString().trim()));
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Desktop shortcut creation interrupted");
        }
        HelperFiles.log("Created desktop shortcut " + link.getAbsolutePath());
        return link;
    }

    private static File createMacShortcut(File desktop, File jar) throws IOException {
        File javaHome = new File(System.getProperty("java.home", ""));
        File java = new File(javaHome, "bin/java");
        String javaCommand = java.isFile() ? shellQuote(java.getAbsolutePath()) : "java";
        File script = new File(desktop, "Morphe Download Helper.command");
        File launcher = new File(jar.getParentFile(), MAC_LAUNCHER);
        String content;
        if (launcher.isFile()) {
            content = "#!/bin/sh\nexec " + shellQuote(launcher.getAbsolutePath())
                    + " \"$@\"\n";
        } else {
            content = "#!/bin/sh\nexec " + javaCommand + " -jar "
                    + shellQuote(jar.getAbsolutePath()) + " \"$@\"\n";
        }
        Files.write(script.toPath(), content.getBytes(StandardCharsets.UTF_8));
        makeExecutable(script);
        HelperFiles.log("Created desktop shortcut " + script.getAbsolutePath());
        return script;
    }

    private static File createLinuxShortcut(File desktop, File jar) throws IOException {
        File icon = extractResource("/icon.png",
                new File(HelperPaths.dataDir(), "icon.png"));
        File entry = new File(desktop, "morphe-download-helper.desktop");
        File javaHome = new File(System.getProperty("java.home", ""));
        File java = new File(javaHome, "bin/java");
        String javaCommand = java.isFile() ? java.getAbsolutePath() : "java";
        File launcher = new File(jar.getParentFile(), LINUX_LAUNCHER);
        String exec = launcher.isFile()
                ? desktopQuote(launcher.getAbsolutePath())
                : desktopQuote(javaCommand) + " -jar "
                + desktopQuote(jar.getAbsolutePath());
        String content = "[Desktop Entry]\n"
                + "Type=Application\n"
                + "Version=1.0\n"
                + "Name=Morphe Download Helper\n"
                + "Comment=Download original APKs for Morphe Desktop\n"
                + "Exec=" + exec + "\n"
                + (icon != null ? "Icon=" + icon.getAbsolutePath() + "\n" : "")
                + "Terminal=false\n"
                + "Categories=Utility;\n";
        Files.write(entry.toPath(), content.getBytes(StandardCharsets.UTF_8));
        makeExecutable(entry);
        HelperFiles.log("Created desktop shortcut " + entry.getAbsolutePath());
        return entry;
    }

    private static File extractResource(String resourcePath, File target) {
        try (InputStream input = DesktopShortcut.class.getResourceAsStream(resourcePath)) {
            if (input == null) {
                return null;
            }
            File parent = target.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.isDirectory()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            Files.copy(input, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (Exception error) {
            HelperFiles.log("Could not extract " + resourcePath, error);
            return null;
        }
    }

    private static void makeExecutable(File file) {
        try {
            Set<PosixFilePermission> permissions = EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE,
                    PosixFilePermission.GROUP_READ,
                    PosixFilePermission.GROUP_EXECUTE,
                    PosixFilePermission.OTHERS_READ,
                    PosixFilePermission.OTHERS_EXECUTE);
            Files.setPosixFilePermissions(file.toPath(), permissions);
        } catch (Exception ignored) {
            try {
                file.setExecutable(true, false);
            } catch (Exception ignoredAgain) {
            }
        }
    }

    private static String psQuote(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    private static String shellQuote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static String desktopQuote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
