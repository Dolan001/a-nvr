package com.example.a_nvr

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Encrypted camera-device secrets only. Camera metadata will be owned by Room. */
internal class CameraCredentialStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "camera_credentials", Context.MODE_PRIVATE)

    fun save(cameraId: String, secret: ByteArray): Boolean {
        require(CameraSecretEnvelope.isValidCameraId(cameraId))
        val sealed = CameraSecretEnvelope.seal(key(), cameraId, secret)
        return preferences.edit().putString(cameraId, sealed).commit()
    }

    fun load(cameraId: String): ByteArray? {
        require(CameraSecretEnvelope.isValidCameraId(cameraId))
        val sealed = preferences.getString(cameraId, null) ?: return null
        return CameraSecretEnvelope.open(key(), cameraId, sealed)
    }

    fun delete(cameraId: String): Boolean {
        require(CameraSecretEnvelope.isValidCameraId(cameraId))
        return preferences.edit().remove(cameraId).commit()
    }

    private fun key(): SecretKey = synchronized(keyLock) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null) as? SecretKey
        existing ?: run {
            val generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
            generator.generateKey()
        }
    }

    private companion object {
        const val KEY_ALIAS = "a_nvr_camera_credentials_v1"
        val keyLock = Any()
    }
}
