package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Small file helpers: atomic JSON writes, stderr logging, and a rolling log file. */
final class HelperFiles {

    private static final Object LOG_LOCK = new Object();
    private static final long MAX_LOG_BYTES = 1024L * 1024L;

    private HelperFiles() {
    }

    /**
     * Writes a UTF-8 file next to its final name and atomically replaces it, so
     * Morphe never reads a half-written progress/result/registration file.
     */
    static void writeStringAtomic(File target, String content) throws IOException {
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create folder " + parent);
        }
        File temp = File.createTempFile(".morphe-helper-", ".tmp", parent);
        try {
            try (FileWriter writer = new FileWriter(temp, StandardCharsets.UTF_8)) {
                writer.write(content);
            }
            try {
                Files.move(temp.toPath(), target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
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

    static String readString(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    static void log(String message) {
        writeLog("I", message, null);
    }

    static void log(String message, Throwable error) {
        writeLog("E", message, error);
    }

    private static void writeLog(String level, String message, Throwable error) {
        String sanitized = LogSanitizer.sanitize(message == null ? "" : message);
        StringBuilder detail = new StringBuilder();
        if (error != null) {
            String errorText = error.getClass().getSimpleName();
            if (error.getMessage() != null && !error.getMessage().isEmpty()) {
                errorText += ": " + error.getMessage();
            }
            detail.append(" [").append(LogSanitizer.sanitize(errorText)).append("]");
            StackTraceElement[] frames = error.getStackTrace();
            int limit = Math.min(frames.length, 10);
            for (int i = 0; i < limit; i++) {
                detail.append(System.lineSeparator())
                        .append("    at ")
                        .append(LogSanitizer.sanitize(frames[i].toString()));
            }
        }
        String prefix = "E".equals(level) ? "[morphe-desktop-helper] " : "[morphe-desktop-helper] ";
        String full = sanitized + detail;
        System.err.println(prefix + full);
        appendLog(timestamp() + " " + level + " " + full);
    }

    static File logFile() {
        return new File(HelperPaths.dataDir(), "logs/helper.log");
    }

    static String readLog() {
        File file = logFile();
        if (!file.isFile()) {
            return "";
        }
        synchronized (LOG_LOCK) {
            try {
                String text = new String(Files.readAllBytes(file.toPath()),
                        StandardCharsets.UTF_8);
                if (text.length() > 200_000) {
                    return text.substring(text.length() - 200_000);
                }
                return text;
            } catch (Exception error) {
                return "(Could not read log: " + error.getMessage() + ")";
            }
        }
    }

    static void clearLog() {
        File file = logFile();
        synchronized (LOG_LOCK) {
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    private static void appendLog(String line) {
        File file = logFile();
        synchronized (LOG_LOCK) {
            try {
                File parent = file.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    return;
                }
                if (file.isFile() && file.length() > MAX_LOG_BYTES) {
                    File previous = new File(parent, "helper.log.prev");
                    //noinspection ResultOfMethodCallIgnored
                    previous.delete();
                    if (!file.renameTo(previous)) {
                        //noinspection ResultOfMethodCallIgnored
                        file.delete();
                    }
                }
                try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8, true)) {
                    writer.write(line);
                    writer.write(System.lineSeparator());
                }
            } catch (Exception ignored) {
            }
        }
    }

    static String sha256(File file) {
        return digest(file, "SHA-256");
    }

    static String sha1(File file) {
        return digest(file, "SHA-1");
    }

    static String md5(File file) {
        return digest(file, "MD5");
    }

    private static String digest(File file, String algorithm) {
        if (file == null || !file.isFile()) {
            return "";
        }
        try (java.io.FileInputStream input = new java.io.FileInputStream(file)) {
            java.security.MessageDigest digest =
                    java.security.MessageDigest.getInstance(algorithm);
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            StringBuilder out = new StringBuilder();
            for (byte b : digest.digest()) {
                out.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return out.toString();
        } catch (Exception error) {
            return "(hash failed: " + error.getMessage() + ")";
        }
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
                .format(new Date());
    }
}
