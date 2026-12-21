package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;

/** Checksum verification helpers for source-specific hashes. */
final class Checksums {

    private Checksums() {
    }

    static String normalizeHex(String value) {
        if (value == null) {
            return "";
        }
        return value.replace(":", "").replace(" ", "").trim().toLowerCase(java.util.Locale.US);
    }

    static String digest(File file, String algorithm) throws IOException {
        String upper = algorithm == null ? "" : algorithm.trim().toUpperCase(java.util.Locale.US);
        String actual;
        if ("MD5".equals(upper)) {
            actual = HelperFiles.md5(file);
        } else if ("SHA-1".equals(upper) || "SHA1".equals(upper)) {
            actual = HelperFiles.sha1(file);
        } else {
            actual = HelperFiles.sha256(file);
        }
        if (actual == null || actual.startsWith("(")) {
            throw new IOException("Could not compute " + algorithm + " checksum");
        }
        return actual;
    }

    /** Verifies a file hash, deleting the file and throwing on mismatch. */
    static void require(File file, String algorithm, String expected,
                        String mismatchMessage) throws IOException {
        String wanted = normalizeHex(expected);
        if (wanted.isEmpty()) {
            return;
        }
        String actual = digest(file, algorithm);
        if (!wanted.equals(actual)) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            throw new IOException(mismatchMessage + " (expected " + wanted
                    + ", got " + actual + ")");
        }
    }
}
