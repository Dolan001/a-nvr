package com.example.a_nvr;

/** Checks packet evidence before a private segment can enter media validation. */
public final class SegmentEvidencePolicy {
    private SegmentEvidencePolicy() {}

    public static boolean plausibleThirtySecondSegment(int nativeResult, long[] stats,
            long fileBytes) {
        if (nativeResult != 0 || stats == null || stats.length != 4 ||
                fileBytes <= 0 || fileBytes > 768L * 1024 * 1024) return false;
        long firstReceiveUtcMs = stats[0];
        long lastReceiveUtcMs = stats[1];
        long sourceSpanUs = stats[2];
        long packets = stats[3];
        return firstReceiveUtcMs > 0 && lastReceiveUtcMs >= firstReceiveUtcMs &&
            lastReceiveUtcMs - firstReceiveUtcMs <= 120_000 &&
            sourceSpanUs >= 25_000_000 && sourceSpanUs <= 120_000_000 && packets >= 2;
    }

    /** Continuous native session result: 0 rotated, 1 stopped, 2 deadline, 3 disconnected. */
    public static boolean plausibleContinuousSegment(int nativeResult, long[] stats,
            long fileBytes, int targetSeconds) {
        if (nativeResult < 0 || nativeResult > 3 || stats == null ||
                stats.length != 6 || fileBytes <= 0 ||
                (targetSeconds != 30 && targetSeconds != 60 &&
                 targetSeconds != 120 && targetSeconds != 300) ||
                fileBytes > 768L * 1024 * 1024) return false;
        long first = stats[0];
        long last = stats[1];
        long span = stats[2];
        long packets = stats[3];
        long minimum = (nativeResult == 1 || nativeResult == 3) ? 1_000_000 :
            (targetSeconds - 5L) * 1_000_000;
        long maximum = targetSeconds * 3_000_000L + 30_000_000L;
        return first > 0 && last >= first &&
            last - first <= maximum / 1000 &&
            span >= minimum && span <= maximum && packets >= 2;
    }
}
