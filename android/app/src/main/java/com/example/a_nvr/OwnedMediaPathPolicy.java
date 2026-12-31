package com.example.a_nvr;

/** Accept only app-generated per-camera video paths before filesystem resolution. */
public final class OwnedMediaPathPolicy {
    private OwnedMediaPathPolicy() {}

    public static boolean videoPath(String cameraId, String relativePath, boolean partial) {
        if (!CameraSecretEnvelope.isValidCameraId(cameraId) || relativePath == null) return false;
        String prefix = "media/v1/" + cameraId + "/video/";
        if (!relativePath.startsWith(prefix)) return false;
        String tail = relativePath.substring(prefix.length());
        return tail.matches("[0-9]{4}/[0-9]{2}/[0-9]{2}/[0-9]{13}_" +
            "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.mkv" +
            (partial ? "\\.part" : ""));
    }

    public static boolean imagePath(String cameraId, String relativePath, boolean partial) {
        if (!CameraSecretEnvelope.isValidCameraId(cameraId) || relativePath == null) return false;
        String prefix = "media/v1/" + cameraId + "/image/";
        if (!relativePath.startsWith(prefix)) return false;
        String tail = relativePath.substring(prefix.length());
        return tail.matches("[0-9]{4}/[0-9]{2}/[0-9]{2}/[0-9]{13}_" +
            "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.jpg" +
            (partial ? "\\.part" : ""));
    }
}
