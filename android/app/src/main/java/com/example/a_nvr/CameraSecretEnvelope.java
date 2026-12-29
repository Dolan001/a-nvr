package com.example.a_nvr;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Versioned AES-GCM envelope bound to one immutable camera UUID. */
public final class CameraSecretEnvelope {
    private static final byte VERSION = 1;
    private static final int TAG_BITS = 128;
    private static final int MAX_ENVELOPE_BYTES = 4096;

    private CameraSecretEnvelope() {}

    public static String seal(SecretKey key, String cameraId, byte[] plaintext)
            throws GeneralSecurityException {
        requireCameraId(cameraId);
        if (plaintext == null || plaintext.length == 0 || plaintext.length > 1024)
            throw new GeneralSecurityException("Invalid secret length");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        cipher.updateAAD(cameraId.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        if (iv == null || iv.length < 12 || iv.length > 16)
            throw new GeneralSecurityException("Invalid IV length");
        byte[] encrypted = cipher.doFinal(plaintext);
        ByteBuffer envelope = ByteBuffer.allocate(2 + iv.length + encrypted.length);
        envelope.put(VERSION).put((byte) iv.length).put(iv).put(encrypted);
        return Base64.getEncoder().encodeToString(envelope.array());
    }

    public static byte[] open(SecretKey key, String cameraId, String encoded)
            throws GeneralSecurityException {
        requireCameraId(cameraId);
        if (encoded == null || encoded.length() == 0 || encoded.length() > 5500)
            throw new GeneralSecurityException("Invalid envelope length");
        final byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException error) {
            throw new GeneralSecurityException("Invalid envelope encoding", error);
        }
        if (bytes.length < 2 + 12 + 16 || bytes.length > MAX_ENVELOPE_BYTES ||
                bytes[0] != VERSION) throw new GeneralSecurityException("Invalid envelope");
        int ivLength = Byte.toUnsignedInt(bytes[1]);
        if (ivLength < 12 || ivLength > 16 || bytes.length < 2 + ivLength + 16)
            throw new GeneralSecurityException("Invalid envelope");
        byte[] iv = new byte[ivLength];
        System.arraycopy(bytes, 2, iv, 0, ivLength);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(cameraId.getBytes(StandardCharsets.UTF_8));
        return cipher.doFinal(bytes, 2 + ivLength, bytes.length - 2 - ivLength);
    }

    private static void requireCameraId(String cameraId) throws GeneralSecurityException {
        if (!isValidCameraId(cameraId))
            throw new GeneralSecurityException("Invalid camera ID");
    }

    public static boolean isValidCameraId(String cameraId) {
        return cameraId != null && cameraId.matches(
            "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    }
}
