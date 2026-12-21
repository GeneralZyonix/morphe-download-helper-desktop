package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Small file helpers: atomic JSON writes and a stderr logger. */
final class HelperFiles {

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
            try (OutputStream out = new FileOutputStream(temp)) {
                out.write(content.getBytes(StandardCharsets.UTF_8));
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
        System.err.println("[morphe-desktop-helper] " + message);
    }

    static void log(String message, Throwable error) {
        String detail = error == null || error.getMessage() == null
                ? "" : ": " + error.getMessage();
        System.err.println("[morphe-desktop-helper] " + message + detail);
    }
}
