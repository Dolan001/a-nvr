package com.example.a_nvr;

/** Routes admitted by the current Phase 0 capture test. Reserved values stay deferred. */
public final class PhaseZeroRoutePolicy {
    private PhaseZeroRoutePolicy() {}

    public static boolean allowsCapture(String routeMode) {
        return "WIFI_LAN".equals(routeMode);
    }
}
