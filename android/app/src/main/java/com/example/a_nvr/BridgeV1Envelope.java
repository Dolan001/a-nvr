package com.example.a_nvr;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;

/** Small, secret-free v1 envelope adapter; malformed outer requests are rejected. */
public final class BridgeV1Envelope {
    private BridgeV1Envelope() {}

    public static Map<String, Object> handle(String method, Object payload,
            Map<String, Object> capabilities) {
        return handle(method, payload, capabilities, null);
    }

    public static Map<String, Object> handle(String method, Object payload,
            Map<String, Object> capabilities, List<Map<String, Object>> cameraViews) {
        if (!(payload instanceof Map)) return null;
        Map<?, ?> request = (Map<?, ?>) payload;
        if (request.size() != 3 || !request.containsKey("v") ||
                !request.containsKey("requestId") || !request.containsKey("args")) return null;
        Object rawId = request.get("requestId");
        if (!(rawId instanceof String) || !canonicalUuid((String) rawId)) return null;
        String requestId = (String) rawId;
        Object version = request.get("v");
        if (!(version instanceof Integer) && !(version instanceof Long)) return null;
        Object rawArgs = request.get("args");
        if (!(rawArgs instanceof Map)) return null;
        Map<?, ?> args = (Map<?, ?>) rawArgs;
        for (Object key : args.keySet()) if (!(key instanceof String)) return null;
        if (((Number) version).longValue() != 1L) {
            return failure(requestId, "VERSION_UNSUPPORTED",
                    "This bridge version is unsupported.", false);
        }
        if (!"getCapabilities".equals(method) && !"listCameras".equals(method)) {
            return failure(requestId, "FEATURE_DEFERRED",
                    "This v1 method is not available in this build.", false);
        }
        if (!args.isEmpty()) {
            return failure(requestId, "INVALID_INPUT",
                    "This method takes no arguments.", false);
        }
        if ("listCameras".equals(method) && cameraViews == null) {
            return failure(requestId, "FEATURE_DEFERRED",
                    "Camera listing is unavailable.", false);
        }
        if ("listCameras".equals(method)) {
            for (Map<String, Object> camera : cameraViews) {
                if (camera == null || camera.size() != 4 ||
                        !(camera.get("cameraId") instanceof String) ||
                        !canonicalUuid((String) camera.get("cameraId")) ||
                        !(camera.get("name") instanceof String) ||
                        !(camera.get("enabled") instanceof Boolean) ||
                        !(camera.get("archived") instanceof Boolean)) {
                    return failure(requestId, "INTERNAL",
                            "Camera view is unavailable.", false);
                }
            }
        }
        Map<String, Object> response = base(requestId, true);
        if ("listCameras".equals(method)) {
            Map<String, Object> data = new HashMap<>();
            data.put("cameras", cameraViews);
            response.put("data", data);
        } else response.put("data", capabilities);
        return response;
    }

    private static boolean canonicalUuid(String value) {
        try { return UUID.fromString(value).toString().equals(value); }
        catch (IllegalArgumentException ignored) { return false; }
    }

    private static Map<String, Object> failure(String requestId, String code,
            String message, boolean retryable) {
        Map<String, Object> response = base(requestId, false);
        Map<String, Object> error = new HashMap<>();
        error.put("code", code);
        error.put("message", message);
        error.put("retryable", retryable);
        response.put("error", error);
        return response;
    }

    private static Map<String, Object> base(String requestId, boolean ok) {
        Map<String, Object> response = new HashMap<>();
        response.put("v", 1);
        response.put("requestId", requestId);
        response.put("ok", ok);
        return response;
    }
}
