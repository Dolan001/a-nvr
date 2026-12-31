package com.example.a_nvr;

/** Rejects unsafe recording/storage policy values before persistence or service use. */
public final class RecorderPolicyRules {
    private static final long GIB = 1024L * 1024 * 1024;

    private RecorderPolicyRules() {}

    public static boolean valid(int segmentSeconds, long quotaBytes,
            long reserveBytes, Integer retentionDays) {
        boolean duration = segmentSeconds == 30 || segmentSeconds == 60 ||
            segmentSeconds == 120 || segmentSeconds == 300;
        boolean age = retentionDays == null || retentionDays == 1 ||
            retentionDays == 3 || retentionDays == 7 || retentionDays == 14;
        return duration && age && quotaBytes >= GIB / 2 &&
            quotaBytes <= 20 * GIB && reserveBytes >= 2 * GIB;
    }

    public static long defaultReserveBytes(long volumeBytes) {
        return Math.max(2 * GIB, volumeBytes / 20);
    }

    /** Whole-GiB quota no greater than half of free space after reserve. */
    public static long defaultQuotaBytes(long availableBytes, long reserveBytes) {
        if (availableBytes <= reserveBytes) return 0;
        return Math.min(20 * GIB,
            ((availableBytes - reserveBytes) / (2 * GIB)) * GIB);
    }
}
