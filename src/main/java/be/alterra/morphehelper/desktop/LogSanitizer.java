package be.alterra.morphehelper.desktop;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Redacts personal paths and secrets before lines reach the local/shared log. */
final class LogSanitizer {

    private static final Pattern SENSITIVE_PARAM = Pattern.compile(
            "(?i)((?:\\?|&(?:amp;)?)"
                    + "(?:key|token|sig|signature|auth|authorization|code|session|"
                    + "cookie|password|passwd|secret|expires|exp|"
                    + "x-amz-[a-z0-9-]+)=)([^&#\\s\"']+)");
    private static final Pattern BEARER = Pattern.compile(
            "(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+");
    private static final Pattern AUTH_HEADER = Pattern.compile(
            "(?i)((?:Authorization|Cookie|Set-Cookie)\\s*:\\s*)[^\\r\\n]+");

    private LogSanitizer() {
    }

    static String sanitize(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String value = text;
        String home = System.getProperty("user.home");
        if (home != null && !home.isEmpty()) {
            value = replaceIgnoreCase(value, home, "<HOME>");
            String slashes = home.replace('\\', '/');
            if (!slashes.equals(home)) {
                value = replaceIgnoreCase(value, slashes, "<HOME>");
            }
            String backslashes = home.replace('/', '\\');
            if (!backslashes.equals(home)) {
                value = replaceIgnoreCase(value, backslashes, "<HOME>");
            }
            String escapedBackslashes = home.replace("\\", "\\\\");
            if (!escapedBackslashes.equals(home)) {
                value = replaceIgnoreCase(value, escapedBackslashes, "<HOME>");
            }
        }
        Matcher params = SENSITIVE_PARAM.matcher(value);
        value = params.replaceAll("$1<redacted>");
        value = BEARER.matcher(value).replaceAll("$1<redacted>");
        value = AUTH_HEADER.matcher(value).replaceAll("$1<redacted>");
        return value;
    }

    private static String replaceIgnoreCase(String text, String needle, String replacement) {
        if (needle == null || needle.isEmpty()) {
            return text;
        }
        int index = text.toLowerCase(Locale.US).indexOf(needle.toLowerCase(Locale.US));
        if (index < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder();
        int from = 0;
        String lowerText = text.toLowerCase(Locale.US);
        String lowerNeedle = needle.toLowerCase(Locale.US);
        int found;
        while ((found = lowerText.indexOf(lowerNeedle, from)) >= 0) {
            out.append(text, from, found).append(replacement);
            from = found + needle.length();
        }
        out.append(text, from, text.length());
        return out.toString();
    }
}
