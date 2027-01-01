package com.example.a_nvr;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import java.util.Arrays;
import java.util.HashSet;

/** Small, secret-free v1 envelope adapter; malformed outer requests are rejected. */
public final class BridgeV1Envelope {
    private BridgeV1Envelope() {}

    public static Map<String, Object> handle(String method, Object payload,
            Map<String, Object> capabilities) {
        return handle(method, payload, capabilities, null);
    }

    public static Map<String, Object> handle(String method, Object payload,
            Map<String, Object> capabilities, List<Map<String, Object>> cameraViews) {
        return handle(method, payload, capabilities, cameraViews, null);
    }

    public static Map<String, Object> handle(String method, Object payload,
            Map<String, Object> capabilities, List<Map<String, Object>> cameraViews,
            Map<String, Object> recorderState) {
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
        if (!"getCapabilities".equals(method) && !"listCameras".equals(method) &&
                !"getRecorderState".equals(method)) {
            return failure(requestId, "FEATURE_DEFERRED",
                    "This v1 method is not available in this build.", false);
        }
        if ("getRecorderState".equals(method)) {
            if (args.size() != 1 || !(args.get("cameraId") instanceof String) ||
                    !canonicalUuid((String) args.get("cameraId"))) {
                return failure(requestId, "INVALID_INPUT",
                        "Select one camera.", false);
            }
            if (recorderState == null) return failure(requestId, "NOT_FOUND",
                    "Recorder state is unavailable.", false);
            if (!recorderState.keySet().equals(new HashSet<>(Arrays.asList(
                    "cameraId", "state", "desired", "active", "mode",
                    "lastPacketUtc", "lastWriteUtc", "lastDurableEndUtc",
                    "lastErrorCode", "gap", "lanReachability", "wanValidation",
                    "routeKind"))) ||
                    !args.get("cameraId").equals(recorderState.get("cameraId")) ||
                    !(recorderState.get("state") instanceof String) ||
                    !(recorderState.get("desired") instanceof Boolean) ||
                    !(recorderState.get("active") instanceof Boolean) ||
                    !(recorderState.get("mode") instanceof String) ||
                    !nullableLong(recorderState.get("lastPacketUtc")) ||
                    !nullableLong(recorderState.get("lastWriteUtc")) ||
                    !nullableLong(recorderState.get("lastDurableEndUtc")) ||
                    !nullableString(recorderState.get("lastErrorCode")) ||
                    !validGap(recorderState.get("gap")) ||
                    !(recorderState.get("lanReachability") instanceof String) ||
                    !(recorderState.get("wanValidation") instanceof String) ||
                    !(recorderState.get("routeKind") instanceof String)) {
                return failure(requestId, "INTERNAL", "Recorder state is invalid.", false);
            }
            Map<String, Object> response = base(requestId, true);
            response.put("data", recorderState);
            return response;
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

    private static boolean nullableLong(Object value) {
        return value == null || value instanceof Long || value instanceof Integer;
    }

    private static boolean nullableString(Object value) {
        return value == null || value instanceof String;
    }

    private static boolean validGap(Object value) {
        if (value == null) return true;
        if (!(value instanceof Map)) return false;
        Map<?, ?> gap = (Map<?, ?>) value;
        return gap.size() == 3 && gap.containsKey("startUtc") &&
            gap.containsKey("endUtc") && gap.containsKey("reason") &&
            gap.get("startUtc") instanceof Long &&
            nullableLong(gap.get("endUtc")) && gap.get("reason") instanceof String;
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
