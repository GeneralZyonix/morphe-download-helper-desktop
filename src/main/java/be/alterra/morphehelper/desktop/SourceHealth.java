package be.alterra.morphehelper.desktop;

import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Per-source success/failure statistics stored under the helper data folder. */
final class SourceHealth {

    static final class Entry {
        final int attempts;
        final int successes;
        final int failures;
        final long lastSuccessAt;
        final long lastFailureAt;
        final long lastDurationMs;
        final String lastError;

        Entry(int attempts, int successes, int failures,
              long lastSuccessAt, long lastFailureAt,
              long lastDurationMs, String lastError) {
            this.attempts = attempts;
            this.successes = successes;
            this.failures = failures;
            this.lastSuccessAt = lastSuccessAt;
            this.lastFailureAt = lastFailureAt;
            this.lastDurationMs = lastDurationMs;
            this.lastError = lastError;
        }
    }

    private SourceHealth() {
    }

    private static File file() {
        return new File(HelperPaths.dataDir(), "source-health.json");
    }

    static synchronized void recordSuccess(String sourceKey, long durationMs) {
        if (sourceKey == null || sourceKey.isEmpty()) {
            return;
        }
        try {
            JSONObject root = loadRoot();
            JSONObject item = root.optJSONObject(sourceKey);
            if (item == null) {
                item = new JSONObject();
            }
            item.put("attempts", item.optInt("attempts", 0) + 1);
            item.put("successes", item.optInt("successes", 0) + 1);
            item.put("lastSuccessAt", System.currentTimeMillis());
            item.put("lastDurationMs", Math.max(0L, durationMs));
            item.put("lastError", "");
            root.put(sourceKey, item);
            saveRoot(root);
        } catch (Exception error) {
            HelperFiles.log("Could not update source health", error);
        }
    }

    static synchronized void recordFailure(String sourceKey, String reason) {
        recordFailure(sourceKey, reason, 0L);
    }

    static synchronized void recordFailure(String sourceKey, String reason,
                                           long durationMs) {
        if (sourceKey == null || sourceKey.isEmpty()) {
            return;
        }
        try {
            JSONObject root = loadRoot();
            JSONObject item = root.optJSONObject(sourceKey);
            if (item == null) {
                item = new JSONObject();
            }
            item.put("attempts", item.optInt("attempts", 0) + 1);
            item.put("failures", item.optInt("failures", 0) + 1);
            item.put("lastFailureAt", System.currentTimeMillis());
            item.put("lastDurationMs", Math.max(0L, durationMs));
            String clean = HelperOutput.cleanMessage(LogSanitizer.sanitize(reason));
            item.put("lastError", clean == null ? "" : clean);
            root.put(sourceKey, item);
            saveRoot(root);
        } catch (Exception error) {
            HelperFiles.log("Could not update source health", error);
        }
    }

    static synchronized Map<String, Entry> snapshot() {
        Map<String, Entry> result = new LinkedHashMap<>();
        try {
            File file = file();
            if (!file.isFile()) {
                return result;
            }
            JSONObject root = loadRoot();
            for (String key : root.keySet()) {
                JSONObject item = root.optJSONObject(key);
                if (item == null) {
                    continue;
                }
                result.put(key, new Entry(
                        item.optInt("attempts", 0),
                        item.optInt("successes", 0),
                        item.optInt("failures", 0),
                        item.optLong("lastSuccessAt", 0L),
                        item.optLong("lastFailureAt", 0L),
                        item.optLong("lastDurationMs", 0L),
                        item.optString("lastError", "")));
            }
        } catch (Exception error) {
            HelperFiles.log("Could not read source health", error);
        }
        return result;
    }

    static synchronized void reset() {
        File file = file();
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    static String summary(Entry entry) {
        if (entry == null || entry.attempts == 0) {
            return Messages.t("source.status.notUsed");
        }
        StringBuilder text = new StringBuilder();
        text.append(Messages.t(entry.attempts == 1
                        ? "source.status.attempts" : "source.status.attemptsMany",
                entry.attempts))
                .append("  ·  ")
                .append(Messages.t("source.status.ok", entry.successes));
        if (entry.failures > 0) {
            text.append("  ·  ")
                    .append(Messages.t("source.status.failed", entry.failures));
        }
        if (entry.lastDurationMs > 0) {
            text.append("  ·  ")
                    .append(Messages.t("source.status.last", entry.lastDurationMs));
        }
        long last = Math.max(entry.lastSuccessAt, entry.lastFailureAt);
        if (last > 0) {
            text.append("  ·  ").append(formatTime(last));
        }
        if (entry.lastError != null && !entry.lastError.isEmpty()) {
            text.append("\n")
                    .append(Messages.t("source.status.lastError", entry.lastError));
        }
        return text.toString();
    }

    private static String formatTime(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                .format(new Date(millis));
    }

    private static JSONObject loadRoot() throws Exception {
        File file = file();
        if (!file.isFile()) {
            return new JSONObject();
        }
        return new JSONObject(HelperFiles.readString(file));
    }

    private static void saveRoot(JSONObject root) throws Exception {
        HelperFiles.writeStringAtomic(file(), root.toString(2));
    }
}
