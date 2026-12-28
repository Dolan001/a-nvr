package com.example.a_nvr;

/** Fixed Phase 0 state transitions. No camera data is accepted or persisted here. */
public final class PhaseZeroStatePolicy {
    private PhaseZeroStatePolicy() {}

    public static boolean isTransient(String state) {
        return "QUEUED".equals(state) || "CONNECTING".equals(state) ||
            "RUNNING_UNVERIFIED".equals(state) || "STOPPING".equals(state);
    }

    public static String afterProcessRestart(String saved) {
        if (saved == null || saved.isEmpty()) return "IDLE";
        if (!saved.matches("[A-Z_]{2,40}")) return "UNKNOWN";
        return isTransient(saved) ? "INTERRUPTED" : saved;
    }

    public static String afterWorkerExit(String current, boolean explicitStop) {
        if (!isTransient(current)) return current;
        return explicitStop ? "STOPPED" : "INTERRUPTED";
    }

    public static String whenServiceAbsent(String current, boolean serviceActive) {
        if (serviceActive || "QUEUED".equals(current)) return current;
        return isTransient(current) ? "INTERRUPTED" : current;
    }
}
