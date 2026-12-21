package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Detects whether a downloaded file is an APK, APKS, XAPK, or APKM archive. */
final class ArchiveInspector {

    private ArchiveInspector() {
    }

    /** Returns {@code apk}, {@code apks}, {@code xapk}, {@code apkm}, or null. */
    static String detect(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        try (ZipFile zip = new ZipFile(file)) {
            boolean rootManifest = zip.getEntry("AndroidManifest.xml") != null;
            boolean toc = zip.getEntry("toc.pb") != null;
            boolean saiMeta = zip.getEntry("meta.sai_v2.json") != null
                    || zip.getEntry("info.json") != null;
            boolean xapkManifest = zip.getEntry("manifest.json") != null;
            boolean hasApkEntry = false;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String entry = entries.nextElement().getName().toLowerCase(Locale.US);
                if (entry.endsWith(".apk")) {
                    hasApkEntry = true;
                    break;
                }
            }
            if (toc) {
                return "apks";
            }
            if (saiMeta) {
                return "apkm";
            }
            if (xapkManifest && hasApkEntry) {
                return "xapk";
            }
            if (rootManifest) {
                return "apk";
            }
            if (hasApkEntry) {
                return "apks";
            }
            return null;
        } catch (IOException ignored) {
            return null;
        }
    }

    static boolean isAllowedExtension(String type) {
        return "apk".equals(type) || "apks".equals(type)
                || "xapk".equals(type) || "apkm".equals(type);
    }
}
