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
}
