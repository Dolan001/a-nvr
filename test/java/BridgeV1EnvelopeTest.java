import com.example.a_nvr.BridgeV1Envelope;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

public final class BridgeV1EnvelopeTest {
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";

    public static void main(String[] args) {
        Map<String, Object> capabilities = new HashMap<>();
        capabilities.put("androidApi", 33);
        capabilities.put("supportedMethods", Collections.singletonList("getCapabilities"));
        Map<String, Object> request = request(1, Collections.emptyMap());
        Map<String, Object> success = BridgeV1Envelope.handle(
            "getCapabilities", request, capabilities);
        if (success == null || !Boolean.TRUE.equals(success.get("ok")) ||
                !ID.equals(success.get("requestId")) ||
                success.get("data") != capabilities || success.containsKey("error"))
            throw new AssertionError("Valid v1 response failed");
        Map<String, Object> camera = new HashMap<>();
        camera.put("cameraId", ID);
        camera.put("name", "Fixture");
        camera.put("enabled", false);
        camera.put("archived", true);
        List<Map<String, Object>> rows = Collections.singletonList(camera);
        Map<String, Object> listed = BridgeV1Envelope.handle(
            "listCameras", request, capabilities, rows);
        if (listed == null || !Boolean.TRUE.equals(listed.get("ok")) ||
                !rows.equals(((Map<?, ?>) listed.get("data")).get("cameras")))
            throw new AssertionError("Camera list response failed");
        expectCode("FEATURE_DEFERRED", BridgeV1Envelope.handle(
            "listCameras", request, capabilities));
        camera.put("password", "synthetic-secret");
        expectCode("INTERNAL", BridgeV1Envelope.handle(
            "listCameras", request, capabilities, rows));
        camera.remove("password");
        Map<String, Object> state = new HashMap<>();
        state.put("cameraId", ID);
        state.put("state", "STOPPED");
        state.put("desired", false);
        state.put("active", false);
        state.put("mode", "CONTINUOUS");
        state.put("lastPacketUtc", null);
        state.put("lastWriteUtc", null);
        state.put("lastDurableEndUtc", 123L);
        state.put("lastErrorCode", null);
        state.put("gap", null);
        state.put("lanReachability", "UNKNOWN");
        state.put("wanValidation", "UNKNOWN");
        state.put("routeKind", "UNKNOWN");
        request.put("args", Collections.singletonMap("cameraId", ID));
        Map<String, Object> health = BridgeV1Envelope.handle(
            "getRecorderState", request, capabilities, null, state);
        if (health == null || !Boolean.TRUE.equals(health.get("ok")) ||
                health.get("data") != state)
            throw new AssertionError("Recorder state response failed");
        state.put("password", "synthetic-secret");
        expectCode("INTERNAL", BridgeV1Envelope.handle(
            "getRecorderState", request, capabilities, null, state));
        state.remove("password");
        request.put("args", Collections.singletonMap("cameraId", "wrong"));
        expectCode("INVALID_INPUT", BridgeV1Envelope.handle(
            "getRecorderState", request, capabilities, null, state));
        request.put("args", Collections.emptyMap());

        request.put("v", 2);
        expectCode("VERSION_UNSUPPORTED", BridgeV1Envelope.handle(
            "getCapabilities", request, capabilities));
        request.put("v", 1);
        request.put("args", Collections.singletonMap("unexpected", true));
        expectCode("INVALID_INPUT", BridgeV1Envelope.handle(
            "getCapabilities", request, capabilities));
        request.put("args", Collections.emptyMap());
        expectCode("FEATURE_DEFERRED", BridgeV1Envelope.handle(
            "startRecording", request, capabilities));
        request.put("requestId", "non-uuid");
        if (BridgeV1Envelope.handle("getCapabilities", request, capabilities) != null)
            throw new AssertionError("Invalid request ID accepted");
        request.put("requestId", ID);
        request.put("password", "synthetic-secret");
        if (BridgeV1Envelope.handle("getCapabilities", request, capabilities) != null)
            throw new AssertionError("Unknown outer field accepted");
    }

    private static Map<String, Object> request(int version, Map<String, Object> args) {
        Map<String, Object> request = new HashMap<>();
        request.put("v", version);
        request.put("requestId", ID);
        request.put("args", args);
        return request;
    }

    private static void expectCode(String code, Map<String, Object> response) {
        if (response == null || !Boolean.FALSE.equals(response.get("ok")) ||
                !ID.equals(response.get("requestId")))
            throw new AssertionError("Failure envelope missing");
        Object error = response.get("error");
        if (!(error instanceof Map) || !code.equals(((Map<?, ?>) error).get("code")))
            throw new AssertionError("Wrong failure code");
    }
}
