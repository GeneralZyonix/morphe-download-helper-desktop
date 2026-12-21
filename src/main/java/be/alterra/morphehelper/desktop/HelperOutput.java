package be.alterra.morphehelper.desktop;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;

/** Writes progress.json and result.json next to request.json for Morphe. */
final class HelperOutput {

    private static final int MAX_MESSAGE_LENGTH = 300;

    private final File requestDir;
    private final Object lock = new Object();
    private long lastProgressAt;
    private String lastProgressText;

    HelperOutput(File requestDir) {
        this.requestDir = requestDir;
    }

    File requestDir() {
        return requestDir;
    }

    /** Throttled progress update; Morphe reads progress.json twice a second. */
    void progress(Long downloadedBytes, Long totalBytes, String message) {
        String clean = cleanMessage(message);
        synchronized (lock) {
            long now = System.currentTimeMillis();
            if (clean != null && clean.equals(lastProgressText)
                    && now - lastProgressAt < 200L) {
                return;
            }
            lastProgressAt = now;
            lastProgressText = clean;
            try {
                JSONObject json = new JSONObject();
                if (downloadedBytes != null) {
                    json.put("downloadedBytes", downloadedBytes.longValue());
                }
                if (totalBytes != null) {
                    json.put("totalBytes", totalBytes.longValue());
                }
                if (clean != null) {
                    json.put("message", clean);
                }
                HelperFiles.writeStringAtomic(
                        new File(requestDir, "progress.json"), json.toString());
            } catch (Exception error) {
                HelperFiles.log("Could not write progress.json", error);
            }
        }
    }

    /** Final optional result.json: failure message or the source host name. */
    void result(String message, String source) throws IOException {
        JSONObject json = new JSONObject();
        String clean = cleanMessage(message);
        if (clean != null) {
            json.put("message", clean);
        }
        if (source != null && source.matches("[A-Za-z0-9.-]{1,253}")) {
            json.put("source", source);
        }
        if (json.length() == 0) {
            resultDelete();
            return;
        }
        HelperFiles.writeStringAtomic(new File(requestDir, "result.json"), json.toString());
    }

    private void resultDelete() {
        File file = new File(requestDir, "result.json");
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    static String cleanMessage(String message) {
        if (message == null) {
            return null;
        }
        String clean = message.replace('\r', ' ').replace('\n', ' ').trim();
        if (clean.isEmpty()) {
            return null;
        }
        return clean.length() <= MAX_MESSAGE_LENGTH
                ? clean : clean.substring(0, MAX_MESSAGE_LENGTH);
    }
}
