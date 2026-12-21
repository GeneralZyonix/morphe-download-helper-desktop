package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** Per-user installer/launcher writer for the desktop helper. */
final class AppInstaller {

    private AppInstaller() {
    }

    static File installDir() {
        String override = System.getProperty("morphe.helper.installDir");
        if (override != null && !override.trim().isEmpty()) {
            return new File(override.trim());
        }
        String home = System.getProperty("user.home", "");
        String os = System.getProperty("os.name", "").toLowerCase(Locale.US);
        if (os.contains("win")) {
            String local = System.getenv("LOCALAPPDATA");
            if (local == null || local.trim().isEmpty()) {
                local = new File(home, "AppData/Local").getAbsolutePath();
            }
            return new File(local, "Programs/MorpheDownloadHelperDesktop");
        }
        if (os.contains("mac")) {
            return new File(home, "Applications/MorpheDownloadHelperDesktop");
        }
        String dataHome = System.getenv("XDG_DATA_HOME");
        if (dataHome == null || dataHome.trim().isEmpty()) {
            dataHome = new File(home, ".local/share").getAbsolutePath();
        }
        return new File(dataHome, "morphe-download-helper-desktop");
    }

    static File resolveInstallDir(HelperSettings settings) {
        if (settings != null && settings.installDir != null
                && !settings.installDir.trim().isEmpty()) {
            return new File(settings.installDir.trim());
        }
        return installDir();
    }

    static File installRunningJar(HelperSettings settings, boolean createShortcut)
            throws IOException {
        File jar = Registration.runningJar();
        if (jar == null) {
            throw new IOException("Run the packaged helper jar to install the app.");
        }
        return installJar(jar, BuildInfo.version(), true, createShortcut, settings);
    }

    static File installRunningJar(boolean createShortcut) throws IOException {
        return installRunningJar(null, createShortcut);
    }

    static File installJar(File sourceJar, String version, boolean register,
                           boolean createShortcut) throws IOException {
        return installJar(sourceJar, version, register, createShortcut, null);
    }

    static File installJar(File sourceJar, String version, boolean register,
                           boolean createShortcut, HelperSettings settings)
            throws IOException {
        if (sourceJar == null || !sourceJar.isFile()) {
            throw new IOException("Helper jar is missing");
        }
        String cleanVersion = version == null ? "" : version.trim();
        if (cleanVersion.startsWith("v") || cleanVersion.startsWith("V")) {
            cleanVersion = cleanVersion.substring(1);
        }
        if (cleanVersion.isEmpty()) {
            cleanVersion = BuildInfo.version();
        }
        File dir = resolveInstallDir(settings);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Could not create install folder " + dir);
        }
        File target = new File(dir, "MorpheDownloadHelperDesktop-v" + cleanVersion + ".jar");
        if (!target.getCanonicalFile().equals(sourceJar.getCanonicalFile())) {
            File temp = File.createTempFile(".morphe-helper-", ".tmp", dir);
            try {
                Files.copy(sourceJar.toPath(), temp.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(temp.toPath(), target.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(temp.toPath(), target.toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                if (temp.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                }
            }
        }
        writeLaunchers(dir);
        HelperFiles.log("Installed helper jar " + target.getAbsolutePath()
                + " version=" + cleanVersion + " size=" + target.length());
        if (register) {
            Registration.writeRegistration(target, cleanVersion);
        }
        if (createShortcut) {
            try {
                DesktopShortcut.createForJar(target);
            } catch (Exception error) {
                HelperFiles.log("Installed app but could not create desktop shortcut", error);
            }
        }
        return target;
    }

    static void writeLaunchers(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Could not create launch folder " + dir);
        }
        File bat = new File(dir, DesktopShortcut.WINDOWS_LAUNCHER);
        Files.write(bat.toPath(), windowsLauncherScript().getBytes(StandardCharsets.UTF_8));
        File command = new File(dir, DesktopShortcut.MAC_LAUNCHER);
        Files.write(command.toPath(), unixLauncherScript(true).getBytes(StandardCharsets.UTF_8));
        makeExecutable(command);
        File shell = new File(dir, DesktopShortcut.LINUX_LAUNCHER);
        Files.write(shell.toPath(), unixLauncherScript(false).getBytes(StandardCharsets.UTF_8));
        makeExecutable(shell);
        HelperFiles.log("Wrote launchers in " + dir.getAbsolutePath());
    }

    static String windowsLauncherScript() {
        return "@echo off\r\n"
                + "setlocal EnableExtensions\r\n"
                + "set \"DIR=%~dp0\"\r\n"
                + "set \"JAR=\"\r\n"
                + "for /f \"delims=\" %%F in ('dir /b /a-d /o-d \"%DIR%MorpheDownloadHelperDesktop*.jar\" 2^>nul') do (\r\n"
                + "    if not defined JAR set \"JAR=%DIR%%%F\"\r\n"
                + ")\r\n"
                + "if not defined JAR (\r\n"
                + "    echo Could not find MorpheDownloadHelperDesktop*.jar next to this file.\r\n"
                + "    pause\r\n"
                + "    exit /b 1\r\n"
                + ")\r\n"
                + "set \"JAVA_EXE=\"\r\n"
                + "for %%J in (javaw.exe java.exe) do (\r\n"
                + "    if not defined JAVA_EXE (\r\n"
                + "        for /f \"delims=\" %%P in ('where %%J 2^>nul') do (\r\n"
                + "            if not defined JAVA_EXE set \"JAVA_EXE=%%P\"\r\n"
                + "        )\r\n"
                + "    )\r\n"
                + ")\r\n"
                + "if not defined JAVA_EXE if defined JAVA_HOME if exist \"%JAVA_HOME%\\bin\\javaw.exe\" set \"JAVA_EXE=%JAVA_HOME%\\bin\\javaw.exe\"\r\n"
                + "if not defined JAVA_EXE if defined JAVA_HOME if exist \"%JAVA_HOME%\\bin\\java.exe\" set \"JAVA_EXE=%JAVA_HOME%\\bin\\java.exe\"\r\n"
                + "if not defined JAVA_EXE (\r\n"
                + "    echo Java 17 or newer was not found.\r\n"
                + "    echo Install Java from https://adoptium.net/ and run this file again.\r\n"
                + "    pause\r\n"
                + "    exit /b 1\r\n"
                + ")\r\n"
                + "start \"\" \"%JAVA_EXE%\" -Dawt.useSystemAAFontSettings=lcd"
                + " -Dswing.aatext=true -Dsun.java2d.uiScale.enabled=true"
                + " -jar \"%JAR%\" %*\r\n"
                + "exit /b 0\r\n";
    }

    static String unixLauncherScript(boolean macPause) {
        String pausePrompt = macPause ? "    printf \"Press Enter to close...\"\n    read _dummy\n" : "";
        return "#!/bin/sh\n"
                + "# Generated by Morphe Download Helper Desktop installer.\n"
                + "DIR=\"$(cd \"$(dirname \"$0\")\" && pwd)\"\n"
                + "JAR=\"$(ls -t \"$DIR\"/MorpheDownloadHelperDesktop*.jar 2>/dev/null | head -n 1)\"\n"
                + "if [ -z \"$JAR\" ]; then\n"
                + "    echo \"Could not find MorpheDownloadHelperDesktop*.jar next to this file.\"\n"
                + pausePrompt
                + "    exit 1\n"
                + "fi\n"
                + "if ! command -v java >/dev/null 2>&1; then\n"
                + "    echo \"Java 17 or newer was not found.\"\n"
                + "    echo \"Install Java from https://adoptium.net/ and try again.\"\n"
                + pausePrompt
                + "    exit 1\n"
                + "fi\n"
                + "exec java -Dawt.useSystemAAFontSettings=lcd"
                + " -Dswing.aatext=true -Dsun.java2d.uiScale.enabled=true"
                + " -jar \"$JAR\" \"$@\"\n";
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
                //noinspection ResultOfMethodCallIgnored
                file.setExecutable(true, false);
            } catch (Exception ignoredAgain) {
            }
        }
    }
}
