package com.example.a_nvr;

/** Local camera setup validation before any credential is stored or sent. */
public final class CameraInputPolicy {
    private CameraInputPolicy() {}

    public static boolean privateIpv4(String host) {
        if (host == null) return false;
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return false;
        int[] bytes = new int[4];
        for (int i = 0; i < 4; i++) {
            if (!parts[i].matches("0|[1-9][0-9]{0,2}")) return false;
            try { bytes[i] = Integer.parseInt(parts[i]); }
            catch (NumberFormatException ignored) { return false; }
            if (bytes[i] > 255) return false;
        }
        return bytes[0] == 10 ||
            (bytes[0] == 172 && bytes[1] >= 16 && bytes[1] <= 31) ||
            (bytes[0] == 192 && bytes[1] == 168) ||
            (bytes[0] == 169 && bytes[1] == 254);
    }

    public static boolean savedCamera(String name, String host, int port,
            String path, String username, String password) {
        if (!validName(name)) return false;
        if (!privateIpv4(host) || port < 1 || port > 65535 ||
                !previewPath(path)) return false;
        return username != null && !username.trim().isEmpty() && username.length() <= 64 &&
            !containsControlOrWhitespace(username, false) &&
            password != null && !password.isEmpty() && password.length() <= 128;
    }

    public static boolean previewPath(String path) {
        return path != null && path.startsWith("/") && path.length() <= 256 &&
            !path.contains("://") && !path.contains("#") &&
            !containsControlOrWhitespace(path, true);
    }

    public static boolean validName(String name) {
        return name != null && !name.trim().isEmpty() && name.length() <= 64 &&
            !containsControlOrWhitespace(name, false);
    }

    private static boolean containsControlOrWhitespace(String value, boolean whitespace) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (Character.isISOControl(character) ||
                    (whitespace && Character.isWhitespace(character))) return true;
        }
        return false;
    }
}
