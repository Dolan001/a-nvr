package com.example.a_nvr;

import java.util.HashMap;
import java.util.Map;

/** Process-local playback leases; deletion and lease acquisition share one lock. */
public final class MediaLeaseRegistry {
    public static final Object LOCK = new Object();
    private static final Map<String, Integer> COUNTS = new HashMap<>();

    private MediaLeaseRegistry() {}

    public static void acquire(String segmentId) {
        synchronized (LOCK) {
            COUNTS.put(segmentId, COUNTS.getOrDefault(segmentId, 0) + 1);
        }
    }

    public static void release(String segmentId) {
        synchronized (LOCK) {
            int count = COUNTS.getOrDefault(segmentId, 0);
            if (count <= 1) COUNTS.remove(segmentId);
            else COUNTS.put(segmentId, count - 1);
        }
    }

    public static boolean leased(String segmentId) {
        synchronized (LOCK) { return COUNTS.getOrDefault(segmentId, 0) > 0; }
    }
}
