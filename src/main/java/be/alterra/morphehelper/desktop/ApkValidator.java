package be.alterra.morphehelper.desktop;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

/**
 * Validates package, exact version/build, and archive type before a file is
 * placed in Morphe's output folder. Mirrors the Android helper's rules.
 */
final class ApkValidator {

    static final class Result {
        final String archiveType;
        final ApkInspector.Metadata metadata;

        Result(String archiveType, ApkInspector.Metadata metadata) {
            this.archiveType = archiveType;
            this.metadata = metadata;
        }
    }

    private ApkValidator() {
    }

    static Result validate(File file, HelperRequest request) throws IOException {
        String type = ArchiveInspector.detect(file);
        if (!ArchiveInspector.isAllowedExtension(type)) {
            throw new IOException("Downloaded file is not an APK or split archive");
        }
        boolean split = !"apk".equals(type);
        if (split && !request.allowSplitArchive) {
            throw new IOException("Downloaded " + type.toUpperCase(Locale.US)
                    + " but this request only accepts a plain APK");
        }
        if (!split && request.prefersSplitArchive()) {
            throw new IOException("Requested a split archive but got a plain APK");
        }

        ApkInspector.Metadata info = ApkInspector.inspect(file, request.packageName);
        if (!request.packageName.equals(info.packageName)) {
            throw new IOException("Downloaded " + type + " is for "
                    + info.packageName + " instead of " + request.packageName);
        }
        if (request.isVersionNameRequested()) {
            if (!sameVersion(info.versionName, request.versionName)) {
                throw new IOException("Downloaded " + type + " is version "
                        + display(info.versionName) + " (" + info.versionCode
                        + "), expected " + expectedVersion(request));
            }
            long[] codes = request.validationCodes();
            if (codes.length > 0
                    && (info.versionCode <= 0 || !contains(codes, info.versionCode))) {
                throw new IOException("Downloaded " + type + " is build "
                        + info.versionCode + ", expected "
                        + expectedCodes(request));
            }
        }
        if (request.minSdk > 0 && info.minSdk > 0 && info.minSdk > request.minSdk) {
            throw new IOException("Downloaded " + type + " requires Android SDK "
                    + info.minSdk + ", above the requested minimum SDK "
                    + request.minSdk);
        }
        return new Result(type, info);
    }

    private static String expectedVersion(HelperRequest request) {
        String name = display(request.versionName);
        long[] codes = request.validationCodes();
        if (codes.length == 0) {
            return name;
        }
        return name + " (" + expectedCodes(request) + ")";
    }

    private static String expectedCodes(HelperRequest request) {
        StringBuilder codes = new StringBuilder();
        for (long code : request.validationCodes()) {
            if (codes.length() > 0) {
                codes.append(", ");
            }
            codes.append(code);
        }
        return codes.toString();
    }

    private static String display(String value) {
        return value == null ? "" : value.trim();
    }

    static boolean sameVersion(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return normalizeVersion(left).equalsIgnoreCase(normalizeVersion(right));
    }

    /**
     * Patch bundles write {@code v1.0.14} while manifests report {@code 1.0.14};
     * APKMirror names can append the build number in parentheses.
     */
    static String normalizeVersion(String value) {
        if (value == null) {
            return "";
        }
        String result = value.trim().replace(" ", "");
        result = result.replaceAll("\\([^)]*\\d[^)]*\\)$", "");
        while (result.startsWith("v") || result.startsWith("V")) {
            result = result.substring(1);
        }
        return result;
    }

    private static boolean contains(long[] values, long target) {
        if (values == null) {
            return false;
        }
        for (long value : values) {
            if (value == target) {
                return true;
            }
        }
        return false;
    }
}
