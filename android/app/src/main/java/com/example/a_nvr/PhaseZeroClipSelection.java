package com.example.a_nvr;

/** Keeps Phase 0 playback tied to a metadata-verified run, not directory recency. */
public final class PhaseZeroClipSelection {
    private PhaseZeroClipSelection() {}

    public static String playableName(String result, String storedName) {
        if (!"CONTAINER_METADATA_OK".equals(result) || storedName == null) return null;
        return storedName.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.mkv\\.part")
            ? storedName : null;
    }
}
