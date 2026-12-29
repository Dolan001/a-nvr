import com.example.a_nvr.CameraSecretEnvelope;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

public final class CameraSecretEnvelopeTest {
    private static final String CAMERA_A = "123e4567-e89b-12d3-a456-426614174000";
    private static final String CAMERA_B = "123e4567-e89b-12d3-a456-426614174001";

    private static void rejects(Checked operation) throws Exception {
        try { operation.run(); } catch (GeneralSecurityException expected) { return; }
        throw new AssertionError("Unsafe envelope accepted");
    }

    private interface Checked { void run() throws Exception; }

    public static void main(String[] args) throws Exception {
        SecretKey key = KeyGenerator.getInstance("AES").generateKey();
        byte[] secret = "synthetic-device-secret".getBytes(StandardCharsets.UTF_8);
        String first = CameraSecretEnvelope.seal(key, CAMERA_A, secret);
        String second = CameraSecretEnvelope.seal(key, CAMERA_A, secret);
        if (first.equals(second)) throw new AssertionError("IV reused");
        if (first.contains("synthetic-device-secret")) throw new AssertionError("Plaintext leaked");
        if (!Arrays.equals(secret, CameraSecretEnvelope.open(key, CAMERA_A, first)))
            throw new AssertionError("Round trip failed");
        rejects(() -> CameraSecretEnvelope.open(key, CAMERA_B, first));
        rejects(() -> CameraSecretEnvelope.open(key, CAMERA_A, first.substring(0, first.length() - 4)));
        rejects(() -> CameraSecretEnvelope.open(key, CAMERA_A, "bad!"));
        rejects(() -> CameraSecretEnvelope.seal(key, "bad-id", secret));
        if (CameraSecretEnvelope.isValidCameraId("bad-id") ||
                !CameraSecretEnvelope.isValidCameraId(CAMERA_A))
            throw new AssertionError("Camera ID validation failed");
        Arrays.fill(secret, (byte) 0);
    }
}
