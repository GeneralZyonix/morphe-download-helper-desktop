package be.alterra.morphehelper.desktop;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Opt-in VirusTotal lookup for a delivered file. Only the SHA-256 hash is
 * queried unless the user explicitly opts in to uploading unknown files.
 */
final class VirusTotalChecker {

    static final String DEFAULT_BASE_URL = "https://www.virustotal.com";
    static final long PUBLIC_UPLOAD_LIMIT_BYTES = 32L * 1024L * 1024L;

    static final class Result {
        final String status;
        final String sha256;
        final int malicious;
        final int suspicious;
        final int harmless;
        final int undetected;
        final String analysisId;
        final String message;
        final List<String> detections;

        Result(String status, String sha256, int malicious, int suspicious,
               int harmless, int undetected, String analysisId,
               String message, List<String> detections) {
            this.status = status;
            this.sha256 = sha256 == null ? "" : sha256;
            this.malicious = malicious;
            this.suspicious = suspicious;
            this.harmless = harmless;
            this.undetected = undetected;
            this.analysisId = analysisId == null ? "" : analysisId;
            this.message = message == null ? "" : message;
            this.detections = detections == null
                    ? new ArrayList<>() : detections;
        }

        int totalEngines() {
            return malicious + suspicious + harmless + undetected;
        }

        String summary() {
            if ("detections".equals(status) || "clean".equals(status)) {
                return "VirusTotal: " + malicious + " malicious, " + suspicious
                        + " suspicious of " + totalEngines() + " engines";
            }
            return message;
        }

        String progressMessage() {
            if ("clean".equals(status)) {
                return "VirusTotal: no detections";
            }
            if ("detections".equals(status)) {
                return "VirusTotal: " + malicious + " malicious, "
                        + suspicious + " suspicious";
            }
            if ("not-found".equals(status)) {
                return "VirusTotal: hash not found";
            }
            if ("disabled".equals(status) || "missing-key".equals(status)) {
                return null;
            }
            return "VirusTotal: " + (message.isEmpty() ? status : message);
        }

        String logSummary() {
            StringBuilder text = new StringBuilder(summary());
            text.append(" status=").append(status);
            if (!sha256.isEmpty()) {
                text.append(" sha256=").append(sha256);
                text.append(" report=https://www.virustotal.com/gui/file/").append(sha256);
            }
            if (!analysisId.isEmpty()) {
                text.append(" analysisId=").append(analysisId);
            }
            if (!detections.isEmpty()) {
                text.append(" detections=[").append(String.join(", ", detections)).append("]");
            }
            return text.toString();
        }
    }

    private final String baseUrl;
    private final OkHttpClient client;
    private final int pollAttempts;
    private final long pollDelayMs;

    private static String defaultBaseUrl() {
        String override = System.getProperty("morphe.helper.virusTotalBaseUrl");
        if (override != null && !override.trim().isEmpty()) {
            return override.trim();
        }
        return DEFAULT_BASE_URL;
    }

    VirusTotalChecker() {
        this(defaultBaseUrl(), new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build(), 6, 3000L);
    }

    VirusTotalChecker(String baseUrl, OkHttpClient client,
                      int pollAttempts, long pollDelayMs) {
        String trimmed = baseUrl == null ? DEFAULT_BASE_URL : baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        this.baseUrl = trimmed;
        this.client = client;
        this.pollAttempts = Math.max(1, pollAttempts);
        this.pollDelayMs = Math.max(0L, pollDelayMs);
    }

    Result check(File file, HelperSettings settings) {
        if (settings == null || !settings.virusTotalEnabled) {
            return new Result("disabled", "", 0, 0, 0, 0, "", "", null);
        }
        if (!settings.hasVirusTotalKey()) {
            return new Result("missing-key", "", 0, 0, 0, 0, "",
                    "VirusTotal is enabled but no API key is set", null);
        }
        String sha256 = HelperFiles.sha256(file);
        if (sha256.isEmpty() || sha256.startsWith("(")) {
            return new Result("error", "", 0, 0, 0, 0, "",
                    "Could not hash file for VirusTotal", null);
        }
        String apiKey = settings.virusTotalApiKey.trim();
        try {
            Request request = new Request.Builder()
                    .url(baseUrl + "/api/v3/files/" + sha256)
                    .header("x-apikey", apiKey)
                    .header("User-Agent", Http.USER_AGENT)
                    .get()
                    .build();
            try (Response response = client.newCall(request).execute()) {
                int code = response.code();
                String body = bodyText(response);
                if (code == 200) {
                    JSONObject root = new JSONObject(body);
                    JSONObject attributes = root.optJSONObject("data") == null
                            ? null : root.optJSONObject("data").optJSONObject("attributes");
                    if (attributes == null) {
                        return new Result("error", sha256, 0, 0, 0, 0, "",
                                "VirusTotal returned an unexpected report", null);
                    }
                    return fromAttributes(sha256, attributes, "", null);
                }
                if (code == 404) {
                    if (!settings.virusTotalUploadUnknown) {
                        return new Result("not-found", sha256, 0, 0, 0, 0, "",
                                "Hash not found on VirusTotal (upload unknown files is off)",
                                null);
                    }
                    if (file == null || !file.isFile()) {
                        return new Result("error", sha256, 0, 0, 0, 0, "",
                                "Downloaded file is missing", null);
                    }
                    if (file.length() > PUBLIC_UPLOAD_LIMIT_BYTES) {
                        return new Result("too-large", sha256, 0, 0, 0, 0, "",
                                "Not on VirusTotal; file exceeds the 32 MB public API upload limit",
                                null);
                    }
                    return uploadAndPoll(file, sha256, apiKey);
                }
                if (code == 401 || code == 403) {
                    return new Result("auth-error", sha256, 0, 0, 0, 0, "",
                            "VirusTotal rejected the API key (HTTP " + code + ")", null);
                }
                if (code == 429) {
                    return new Result("rate-limited", sha256, 0, 0, 0, 0, "",
                            "VirusTotal rate limit reached (HTTP 429)", null);
                }
                return new Result("error", sha256, 0, 0, 0, 0, "",
                        "VirusTotal HTTP " + code, null);
            }
        } catch (Exception error) {
            String message = error.getMessage();
            return new Result("error", sha256, 0, 0, 0, 0, "",
                    "VirusTotal request failed: "
                            + (message == null || message.isEmpty()
                            ? error.getClass().getSimpleName() : message), null);
        }
    }

    private Result uploadAndPoll(File file, String sha256, String apiKey)
            throws IOException {
        RequestBody fileBody = RequestBody.create(file,
                MediaType.parse("application/octet-stream"));
        MultipartBody multipart = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.getName(), fileBody)
                .build();
        Request upload = new Request.Builder()
                .url(baseUrl + "/api/v3/files")
                .header("x-apikey", apiKey)
                .header("User-Agent", Http.USER_AGENT)
                .post(multipart)
                .build();
        String analysisId = "";
        try (Response response = client.newCall(upload).execute()) {
            int code = response.code();
            String body = bodyText(response);
            if (code == 401 || code == 403) {
                return new Result("auth-error", sha256, 0, 0, 0, 0, "",
                        "VirusTotal rejected the API key (HTTP " + code + ")", null);
            }
            if (code == 429) {
                return new Result("rate-limited", sha256, 0, 0, 0, 0, "",
                        "VirusTotal rate limit reached (HTTP 429)", null);
            }
            if (code != 200 && code != 201) {
                return new Result("error", sha256, 0, 0, 0, 0, "",
                        "VirusTotal upload HTTP " + code, null);
            }
            JSONObject root = new JSONObject(body);
            analysisId = root.optJSONObject("data") == null
                    ? "" : root.optJSONObject("data").optString("id", "");
            if (analysisId.isEmpty()) {
                return new Result("uploaded-pending", sha256, 0, 0, 0, 0, "",
                        "Uploaded to VirusTotal; analysis id missing", null);
            }
        }
        Result last = new Result("uploaded-pending", sha256, 0, 0, 0, 0,
                analysisId, "Uploaded to VirusTotal; analysis pending", null);
        String encodedId = URLEncoder.encode(analysisId, StandardCharsets.UTF_8.name())
                .replace("+", "%20");
        for (int attempt = 0; attempt < pollAttempts; attempt++) {
            if (pollDelayMs > 0L) {
                try {
                    Thread.sleep(pollDelayMs);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            Request poll = new Request.Builder()
                    .url(baseUrl + "/api/v3/analyses/" + encodedId)
                    .header("x-apikey", apiKey)
                    .header("User-Agent", Http.USER_AGENT)
                    .get()
                    .build();
            try (Response response = client.newCall(poll).execute()) {
                if (response.code() != 200) {
                    continue;
                }
                JSONObject root = new JSONObject(bodyText(response));
                JSONObject attributes = root.optJSONObject("data") == null
                        ? null : root.optJSONObject("data").optJSONObject("attributes");
                if (attributes == null) {
                    continue;
                }
                String state = attributes.optString("status", "");
                if ("completed".equalsIgnoreCase(state)
                        && attributes.optJSONObject("stats") != null) {
                    return fromAttributes(sha256, attributes, analysisId,
                            attributes.optJSONObject("stats"));
                }
                last = new Result("uploaded-pending", sha256, 0, 0, 0, 0,
                        analysisId, "Uploaded to VirusTotal; analysis "
                        + (state.isEmpty() ? "pending" : state), null);
            }
        }
        return last;
    }

    private static Result fromAttributes(String sha256, JSONObject attributes,
                                         String analysisId, JSONObject explicitStats) {
        JSONObject stats = explicitStats != null
                ? explicitStats : attributes.optJSONObject("last_analysis_stats");
        if (stats == null) {
            return new Result("error", sha256, 0, 0, 0, 0, analysisId,
                    "VirusTotal report has no analysis stats", null);
        }
        int malicious = stats.optInt("malicious", 0);
        int suspicious = stats.optInt("suspicious", 0);
        int harmless = stats.optInt("harmless", 0);
        int undetected = stats.optInt("undetected", 0);
        List<String> detections = new ArrayList<>();
        JSONObject results = attributes.optJSONObject("last_analysis_results");
        if (results != null) {
            for (String engine : results.keySet()) {
                JSONObject entry = results.optJSONObject(engine);
                if (entry == null) {
                    continue;
                }
                String category = entry.optString("category", "");
                if (!"malicious".equals(category) && !"suspicious".equals(category)) {
                    continue;
                }
                String label = entry.optString("result", category);
                if (label.isEmpty()) {
                    label = category;
                }
                detections.add(engine + ": " + label);
                if (detections.size() >= 8) {
                    break;
                }
            }
        }
        String status = (malicious > 0 || suspicious > 0) ? "detections" : "clean";
        String message = status.equals("clean")
                ? "No malicious or suspicious detections"
                : malicious + " malicious and " + suspicious + " suspicious engines";
        return new Result(status, sha256, malicious, suspicious, harmless,
                undetected, analysisId, message, detections);
    }

    private static String bodyText(Response response) throws IOException {
        ResponseBody body = response.body();
        return body == null ? "" : body.string();
    }
}
