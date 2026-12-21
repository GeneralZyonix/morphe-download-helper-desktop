package be.alterra.morphehelper.desktop;

import net.dongliu.apk.parser.ApkFile;
import net.dongliu.apk.parser.bean.ApkSignStatus;
import net.dongliu.apk.parser.bean.CertificateMeta;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Reads APK signing status and certificate details without Android tooling. */
final class ApkSignatureInspector {

    static final class CertificateInfo {
        final String subject;
        final String issuer;
        final String sha256;
        final String md5;
        final String signAlgorithm;
        final String validFrom;
        final String validTo;

        CertificateInfo(String subject, String issuer, String sha256, String md5,
                        String signAlgorithm, String validFrom, String validTo) {
            this.subject = safe(subject);
            this.issuer = safe(issuer);
            this.sha256 = safe(sha256);
            this.md5 = safe(md5);
            this.signAlgorithm = safe(signAlgorithm);
            this.validFrom = safe(validFrom);
            this.validTo = safe(validTo);
        }
    }

    static final class SignatureInfo {
        final String verifyStatus;
        final List<CertificateInfo> certificates;
        final String error;

        SignatureInfo(String verifyStatus, List<CertificateInfo> certificates,
                      String error) {
            this.verifyStatus = verifyStatus == null ? "" : verifyStatus;
            this.certificates = certificates == null
                    ? new ArrayList<>() : certificates;
            this.error = error == null ? "" : error;
        }

        boolean hasCertificates() {
            return !certificates.isEmpty();
        }

        String summary() {
            StringBuilder text = new StringBuilder();
            text.append("status=").append(verifyStatus);
            if (!error.isEmpty()) {
                text.append(" error=").append(error);
            }
            for (int i = 0; i < certificates.size(); i++) {
                CertificateInfo cert = certificates.get(i);
                text.append(" cert").append(i + 1)
                        .append("=[").append(cert.subject)
                        .append(" sha256=").append(cert.sha256)
                        .append(" algorithm=").append(cert.signAlgorithm).append("]");
            }
            return text.toString();
        }
    }

    private ApkSignatureInspector() {
    }

    static SignatureInfo inspect(File file) {
        if (file == null || !file.isFile()) {
            return new SignatureInfo("error", null, "File is missing");
        }
        String type = ArchiveInspector.detect(file);
        if (!"apk".equals(type)) {
            return new SignatureInfo("split-archive", null, "");
        }
        try (ApkFile apk = new ApkFile(file)) {
            String verifyStatus = "unknown";
            try {
                ApkSignStatus status = apk.verifyApk();
                if (status != null) {
                    verifyStatus = status.name();
                }
            } catch (Exception error) {
                verifyStatus = "error";
            }
            Map<String, CertificateInfo> unique = new LinkedHashMap<>();
            String certificateError = "";
            try {
                collectCertificates(apk.getCertificateMetaList(), unique);
            } catch (Exception error) {
                certificateError = messageOf(error);
            }
            try {
                Map<String, List<CertificateMeta>> all = apk.getAllCertificateMetas();
                if (all != null) {
                    for (List<CertificateMeta> metas : all.values()) {
                        collectCertificates(metas, unique);
                    }
                }
            } catch (Exception ignored) {
            }
            try {
                List<net.dongliu.apk.parser.bean.ApkV2Signer> v2 = apk.getApkV2Singers();
                if (v2 != null) {
                    for (net.dongliu.apk.parser.bean.ApkV2Signer signer : v2) {
                        if (signer != null) {
                            collectCertificates(signer.getCertificateMetas(), unique);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            if (unique.isEmpty() && !certificateError.isEmpty()
                    && !"signed".equalsIgnoreCase(verifyStatus)) {
                return new SignatureInfo(verifyStatus, null, certificateError);
            }
            return new SignatureInfo(verifyStatus,
                    new ArrayList<>(unique.values()), "");
        } catch (Exception error) {
            return new SignatureInfo("error", null, messageOf(error));
        }
    }

    private static String messageOf(Throwable error) {
        String message = error == null ? null : error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return error == null ? "unknown" : error.getClass().getSimpleName();
        }
        return message;
    }

    private static void collectCertificates(List<CertificateMeta> metas,
                                            Map<String, CertificateInfo> unique) {
        if (metas == null) {
            return;
        }
        for (CertificateMeta meta : metas) {
            if (meta == null) {
                continue;
            }
            CertificateInfo info = toInfo(meta);
            String key = info.sha256.isEmpty()
                    ? info.subject + "|" + info.md5 : info.sha256;
            if (!unique.containsKey(key)) {
                unique.put(key, info);
            }
        }
    }

    private static CertificateInfo toInfo(CertificateMeta meta) {
        String subject = "";
        String issuer = "";
        String sha256 = "";
        String md5 = "";
        String algorithm = meta.getSignAlgorithm();
        String validFrom = "";
        String validTo = "";
        byte[] data = meta.getData();
        if (data != null && data.length > 0) {
            sha256 = sha256Hex(data);
            md5 = md5Hex(data);
            try {
                CertificateFactory factory = CertificateFactory.getInstance("X.509");
                java.security.cert.Certificate parsed = factory.generateCertificate(
                        new ByteArrayInputStream(data));
                if (parsed instanceof X509Certificate) {
                    X509Certificate cert = (X509Certificate) parsed;
                    subject = cert.getSubjectX500Principal().getName();
                    issuer = cert.getIssuerX500Principal().getName();
                    validFrom = formatDate(cert.getNotBefore());
                    validTo = formatDate(cert.getNotAfter());
                }
            } catch (Exception ignored) {
            }
        }
        if (md5.isEmpty()) {
            md5 = meta.getCertMd5() == null ? "" : meta.getCertMd5();
        }
        return new CertificateInfo(subject, issuer, sha256, md5, algorithm,
                validFrom, validTo);
    }

    private static String formatDate(Date date) {
        if (date == null) {
            return "";
        }
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd",
                Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(date);
    }

    private static String sha256Hex(byte[] data) {
        return hex(data, "SHA-256");
    }

    private static String md5Hex(byte[] data) {
        return hex(data, "MD5");
    }

    private static String hex(byte[] data, String algorithm) {
        try {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            StringBuilder out = new StringBuilder();
            for (byte b : digest.digest(data)) {
                out.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return out.toString();
        } catch (Exception error) {
            return "";
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
