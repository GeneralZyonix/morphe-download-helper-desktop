package be.alterra.morphehelper.desktop;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Validated APK cache keyed by the exact desktop request. */
final class CacheStore {

    static final class Cached {
        final File file;
        final String archiveType;
        final String sourceHost;

        Cached(File file, String archiveType, String sourceHost) {
            this.file = file;
            this.archiveType = archiveType;
            this.sourceHost = sourceHost;
        }
    }

    static final class Stats {
        final int files;
        final long bytes;

        Stats(int files, long bytes) {
            this.files = files;
            this.bytes = bytes;
        }
    }

    private CacheStore() {
    }

    static File cacheDir() {
        return new File(HelperPaths.dataDir(), "cache");
    }

    static Cached lookup(HelperRequest request, HelperSettings settings) {
        if (settings == null || !settings.cacheEnabled) {
            return null;
        }
        String key = requestKey(request);
        File metaFile = new File(cacheDir(), "cache-" + key + ".json");
        if (!metaFile.isFile()) {
            return null;
        }
        try {
            JSONObject meta = new JSONObject(HelperFiles.readString(metaFile));
            long savedAt = meta.optLong("savedAt", 0L);
            long maxAge = Math.max(1, settings.cacheMaxAgeDays) * 24L * 60L * 60L * 1000L;
            if (savedAt <= 0 || System.currentTimeMillis() - savedAt > maxAge) {
                HelperFiles.log("Cache entry expired for " + request.packageName
                        + " " + request.versionOrAny());
                removeEntry(key);
                return null;
            }
            String fileName = meta.optString("file", "");
            if (fileName.isEmpty() || fileName.contains("/") || fileName.contains("\\")) {
                return null;
            }
            File data = new File(cacheDir(), fileName);
            if (!data.isFile()) {
                HelperFiles.log("Cache data file missing for " + request.packageName
                        + " " + request.versionOrAny());
                removeEntry(key);
                return null;
            }
            String type = meta.optString("archiveType", "");
            if (!ArchiveInspector.isAllowedExtension(type)) {
                HelperFiles.log("Cache entry has invalid archive type: " + type);
                removeEntry(key);
                return null;
            }
            return new Cached(data, type, meta.optString("source", ""));
        } catch (Exception error) {
            HelperFiles.log("Could not read cache entry", error);
            removeEntry(key);
            return null;
        }
    }

    static void store(File validatedFile, HelperRequest request, String sourceHost) {
        if (validatedFile == null || !validatedFile.isFile()) {
            return;
        }
        String type = ArchiveInspector.detect(validatedFile);
        if (!ArchiveInspector.isAllowedExtension(type)) {
            return;
        }
        String key = requestKey(request);
        File dir = cacheDir();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            HelperFiles.log("Could not create cache folder " + dir);
            return;
        }
        String dataName = "cache-" + key + "." + type;
        File data = new File(dir, dataName);
        File temp = new File(dir, ".cache-" + key + ".tmp");
        try {
            Files.copy(validatedFile.toPath(), temp.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp.toPath(), data.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            JSONObject meta = new JSONObject();
            meta.put("file", dataName);
            meta.put("archiveType", type);
            meta.put("source", sourceHost == null ? "" : sourceHost);
            meta.put("savedAt", System.currentTimeMillis());
            meta.put("packageName", request.packageName);
            meta.put("versionName", request.versionName == null ? "" : request.versionName);
            meta.put("versionCode", request.preferredCode());
            HelperFiles.writeStringAtomic(new File(dir, "cache-" + key + ".json"),
                    meta.toString(2));
            HelperFiles.log("Cached validated " + type + " for " + request.packageName
                    + " " + request.versionOrAny()
                    + " source=" + (sourceHost == null ? "" : sourceHost)
                    + " size=" + data.length());
            pruneOldEntries();
        } catch (Exception error) {
            HelperFiles.log("Could not store cache entry", error);
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    static void removeEntry(String key) {
        File dir = cacheDir();
        File meta = new File(dir, "cache-" + key + ".json");
        if (meta.isFile()) {
            try {
                JSONObject root = new JSONObject(HelperFiles.readString(meta));
                String file = root.optString("file", "");
                if (!file.isEmpty() && !file.contains("/") && !file.contains("\\")) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(dir, file).delete();
                }
            } catch (Exception ignored) {
            }
            //noinspection ResultOfMethodCallIgnored
            meta.delete();
        }
    }

    static Stats stats() {
        File dir = cacheDir();
        File[] files = dir.listFiles();
        if (files == null) {
            return new Stats(0, 0L);
        }
        int count = 0;
        long bytes = 0;
        for (File file : files) {
            if (file.isFile() && file.getName().matches("cache-[0-9a-f]+\\.(apk|apkm|apks|xapk)")) {
                count++;
                bytes += file.length();
            }
        }
        return new Stats(count, bytes);
    }

    static void clear() {
        File dir = cacheDir();
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isFile() && file.getName().startsWith("cache-")) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    private static void pruneOldEntries() {
        HelperSettings settings = HelperSettings.load();
        long maxAge = Math.max(1, settings.cacheMaxAgeDays) * 24L * 60L * 60L * 1000L;
        long maxBytes = Math.max(64L, settings.cacheMaxSizeMb) * 1024L * 1024L;
        File dir = cacheDir();
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        List<EntryInfo> entries = new ArrayList<>();
        long totalBytes = 0L;
        for (File file : files) {
            if (!file.isFile() || !file.getName().startsWith("cache-")
                    || !file.getName().endsWith(".json")) {
                continue;
            }
            try {
                JSONObject root = new JSONObject(HelperFiles.readString(file));
                long savedAt = root.optLong("savedAt", 0L);
                String dataName = root.optString("file", "");
                long size = dataName.isEmpty() ? 0L
                        : new File(dir, dataName).length();
                String key = file.getName().substring("cache-".length(),
                        file.getName().length() - ".json".length());
                if (savedAt <= 0 || System.currentTimeMillis() - savedAt > maxAge) {
                    removeEntry(key);
                    continue;
                }
                entries.add(new EntryInfo(key, savedAt, size));
                totalBytes += size;
            } catch (Exception ignored) {
            }
        }
        entries.sort((left, right) -> Long.compare(left.savedAt, right.savedAt));
        for (EntryInfo entry : entries) {
            if (totalBytes <= maxBytes) {
                break;
            }
            HelperFiles.log("Cache size limit exceeded; removing oldest entry "
                    + entry.key + " (" + entry.size + " bytes)");
            removeEntry(entry.key);
            totalBytes -= entry.size;
        }
        if (entries.size() > 0) {
            HelperFiles.log("Cache prune complete: remainingBytes=" + totalBytes
                    + " maxBytes=" + maxBytes + " maxAgeDays="
                    + settings.cacheMaxAgeDays);
        }
    }

    private static final class EntryInfo {
        final String key;
        final long savedAt;
        final long size;

        EntryInfo(String key, long savedAt, long size) {
            this.key = key;
            this.savedAt = savedAt;
            this.size = size;
        }
    }

    private static String requestKey(HelperRequest request) {
        StringBuilder key = new StringBuilder();
        key.append(request.packageName).append('|')
                .append(request.versionName == null ? "" : request.versionName).append('|');
        long[] codes = request.validationCodes();
        for (long code : codes) {
            key.append(code).append(',');
        }
        key.append('|').append(request.deviceVersionCode).append('|')
                .append(request.allowSplitArchive).append('|')
                .append(request.fileType == null ? "" : request.fileType).append('|');
        for (String abi : request.supportedAbis) {
            key.append(abi).append(',');
        }
        key.append('|').append(request.formFactor);
        return sha256Short(key.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256Short(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 12 && i < hash.length; i++) {
                out.append(String.format(Locale.US, "%02x", hash[i] & 0xff));
            }
            return out.toString();
        } catch (Exception error) {
            return Integer.toHexString(new String(data, StandardCharsets.UTF_8).hashCode());
        }
    }
}
