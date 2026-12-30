package com.example.a_nvr;

/** A native keyframe rotation is not an outage solely because file finalization took time. */
public final class ContinuousBoundaryPolicy {
    private ContinuousBoundaryPolicy() {}

    public static boolean hasGap(boolean newConnection, long previousEndUtc,
            long nextStartUtc, long previousDtsUs, long nextDtsUs) {
        if (nextStartUtc <= previousEndUtc) return false;
        if (newConnection) return true;
        return previousDtsUs != Long.MIN_VALUE && nextDtsUs != Long.MIN_VALUE &&
            nextDtsUs - previousDtsUs > 500_000L;
    }
}
