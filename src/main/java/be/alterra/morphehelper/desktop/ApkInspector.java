package be.alterra.morphehelper.desktop;

import net.dongliu.apk.parser.parser.BinaryXmlParser;
import net.dongliu.apk.parser.parser.XmlStreamer;
import net.dongliu.apk.parser.struct.xml.Attributes;
import net.dongliu.apk.parser.struct.xml.XmlCData;
import net.dongliu.apk.parser.struct.xml.XmlNamespaceEndTag;
import net.dongliu.apk.parser.struct.xml.XmlNamespaceStartTag;
import net.dongliu.apk.parser.struct.xml.XmlNodeEndTag;
import net.dongliu.apk.parser.struct.xml.XmlNodeStartTag;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** Reads package, version, and minSdk from an APK or split archive without Android. */
final class ApkInspector {

    static final class Metadata {
        final String packageName;
        final String versionName;
        final long versionCode;
        final int minSdk;

        Metadata(String packageName, String versionName, long versionCode, int minSdk) {
            this.packageName = packageName;
            this.versionName = versionName;
            this.versionCode = versionCode;
            this.minSdk = minSdk;
        }
    }

    /** Collects the attributes of the root manifest element. */
    private static final class ManifestStreamer implements XmlStreamer {
        String packageName;
        String versionName;
        long versionCode = -1;
        int minSdkVersion = -1;

        @Override
        public void onStartTag(XmlNodeStartTag tag) {
            Attributes attributes = tag.getAttributes();
            if (attributes == null) {
                return;
            }
            if ("manifest".equals(tag.getName()) && packageName == null) {
                packageName = attributes.getString("package");
                versionName = attributes.getString("versionName");
                String code = attributes.getString("versionCode");
                if (code != null) {
                    try {
                        versionCode = Long.parseLong(code.trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (versionName != null && versionName.startsWith("resourceId:")) {
                    versionName = null;
                }
                if (versionName != null) {
                    versionName = versionName.trim();
                }
            } else if ("uses-sdk".equals(tag.getName())) {
                String minSdk = attributes.getString("minSdkVersion");
                if (minSdk != null) {
                    try {
                        minSdkVersion = Integer.parseInt(minSdk.trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        @Override
        public void onEndTag(XmlNodeEndTag xmlNodeEndTag) {
        }

        @Override
        public void onCData(XmlCData xmlCData) {
        }

        @Override
        public void onNamespaceStart(XmlNamespaceStartTag tag) {
        }

        @Override
        public void onNamespaceEnd(XmlNamespaceEndTag tag) {
        }
    }

    private ApkInspector() {
    }

    /**
     * Inspects the file and prefers an APK entry whose package matches the
     * request, so unrelated nested files cannot mask the real build.
     */
    static Metadata inspect(File file, String expectedPackage) throws IOException {
        String type = ArchiveInspector.detect(file);
        if ("apk".equals(type)) {
            try (ZipFile zip = new ZipFile(file)) {
                ZipEntry manifest = zip.getEntry("AndroidManifest.xml");
                if (manifest == null) {
                    throw new IOException("Downloaded APK has no AndroidManifest.xml");
                }
                Metadata metadata = parseManifestBytes(readEntry(zip, manifest, 8 * 1024 * 1024));
                if (metadata == null) {
                    throw new IOException("Downloaded APK manifest could not be read");
                }
                return metadata;
            }
        }
        if (!ArchiveInspector.isAllowedExtension(type)) {
            throw new IOException("Downloaded file is not an APK or split archive");
        }
        return inspectArchive(file, expectedPackage);
    }

    private static Metadata inspectArchive(File file, String expectedPackage)
            throws IOException {
        Metadata first = null;
        Metadata firstMatching = null;
        Metadata fallbackManifest = null;
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry manifestEntry = zip.getEntry("manifest.json");
            if (manifestEntry != null) {
                fallbackManifest = readXapkManifest(readEntryText(zip, manifestEntry, 512 * 1024));
            }

            // Prefer files called "base" first, as Android does, then fall back
            // to randomly named splits.
            Metadata firstBaseMatching = null;
            Metadata firstBase = null;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String lower = entry.getName().toLowerCase(Locale.US);
                if (!lower.endsWith(".apk")) {
                    continue;
                }
                Metadata metadata = readNestedManifest(zip, entry);
                if (metadata == null) {
                    continue;
                }
                if (first == null) {
                    first = metadata;
                }
                boolean matches = expectedPackage != null
                        && expectedPackage.equals(metadata.packageName);
                if (matches && firstMatching == null) {
                    firstMatching = metadata;
                }
                if (lower.contains("base")) {
                    if (firstBase == null) {
                        firstBase = metadata;
                    }
                    if (matches && firstBaseMatching == null) {
                        firstBaseMatching = metadata;
                    }
                }
            }
            if (firstBaseMatching != null) {
                return firstBaseMatching;
            }
            if (firstMatching != null) {
                return firstMatching;
            }
            if (firstBase != null) {
                return firstBase;
            }
            if (first != null) {
                return first;
            }
        }
        if (fallbackManifest != null) {
            return fallbackManifest;
        }
        throw new IOException("Downloaded archive does not contain a readable APK");
    }

    private static Metadata readXapkManifest(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(text);
            String packageName = root.optString("package_name", "").trim();
            if (packageName.isEmpty()) {
                return null;
            }
            String versionName = root.optString("version_name", "").trim();
            long versionCode = parseLong(root.opt("version_code"), -1L);
            int minSdk = (int) parseLong(root.opt("min_sdk_version"), -1L);
            return new Metadata(packageName, versionName, versionCode, minSdk);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static long parseLong(Object value, long fallback) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(String.valueOf(value).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    private static Metadata readNestedManifest(ZipFile zip, ZipEntry entry) {
        try (InputStream input = zip.getInputStream(entry);
             ZipInputStream nested = new ZipInputStream(new BufferedInputStream(input))) {
            ZipEntry child;
            while ((child = nested.getNextEntry()) != null) {
                if ("AndroidManifest.xml".equals(child.getName())) {
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    byte[] buffer = new byte[16 * 1024];
                    int total = 0;
                    int read;
                    while ((read = nested.read(buffer)) != -1) {
                        total += read;
                        if (total > 8 * 1024 * 1024) {
                            return null;
                        }
                        output.write(buffer, 0, read);
                    }
                    return parseManifestBytes(output.toByteArray());
                }
                nested.closeEntry();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Metadata parseManifestBytes(byte[] manifest) {
        if (manifest == null || manifest.length == 0) {
            return null;
        }
        try {
            ManifestStreamer streamer = new ManifestStreamer();
            BinaryXmlParser parser = new BinaryXmlParser(ByteBuffer.wrap(manifest), null);
            parser.setXmlStreamer(streamer);
            parser.parse();
            if (streamer.packageName == null || streamer.packageName.isEmpty()) {
                return null;
            }
            return new Metadata(streamer.packageName.trim(),
                    streamer.versionName == null ? "" : streamer.versionName,
                    streamer.versionCode, streamer.minSdkVersion);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static byte[] readEntry(ZipFile zip, ZipEntry entry, int maxBytes)
            throws IOException {
        try (InputStream input = zip.getInputStream(entry);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16 * 1024];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IOException("Entry is too large: " + entry.getName());
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private static String readEntryText(ZipFile zip, ZipEntry entry, int maxBytes)
            throws IOException {
        return new String(readEntry(zip, entry, maxBytes),
                java.nio.charset.StandardCharsets.UTF_8);
    }
}
