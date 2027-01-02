package com.example.a_nvr;

import java.util.HashSet;
import java.util.Set;

/** Camera-local event episode reducer. Caller serializes one provider generation. */
public final class EventEpisodePolicy {
    public enum Action { NONE, OPEN, CLOSE, CLOSE_UNCERTAIN, CAPACITY_ERROR }

    private static final int MAX_ACTIVE_KEYS = 64;
    private static final long MAX_EPISODE_MS = 5L * 60 * 1000;
    private final Set<String> active = new HashSet<>();
    private long openedElapsedMs = -1;

    public Action accept(OnvifProbeXml.MotionTransition transition, long elapsedMs) {
        if (transition == null || elapsedMs < 0) return Action.NONE;
        String key = transition.topic + '\u0000' + transition.source;
        if ("START".equals(transition.edge)) {
            if (active.contains(key)) return Action.NONE;
            if (active.size() >= MAX_ACTIVE_KEYS) return Action.CAPACITY_ERROR;
            active.add(key);
            if (active.size() == 1) {
                openedElapsedMs = elapsedMs;
                return Action.OPEN;
            }
            return Action.NONE;
        }
        if (!"END".equals(transition.edge) || !active.remove(key)) return Action.NONE;
        if (!active.isEmpty()) return Action.NONE;
        openedElapsedMs = -1;
        return Action.CLOSE;
    }

    public Action watchdog(long elapsedMs) {
        if (active.isEmpty() || openedElapsedMs < 0 ||
            elapsedMs < openedElapsedMs || elapsedMs - openedElapsedMs < MAX_EPISODE_MS)
            return Action.NONE;
        return lost();
    }

    public Action lost() {
        if (active.isEmpty()) return Action.NONE;
        active.clear();
        openedElapsedMs = -1;
        return Action.CLOSE_UNCERTAIN;
    }

    public boolean isActive() { return !active.isEmpty(); }
}
