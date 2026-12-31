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

    /** One preferences commit stages the encrypted secret and its reconciliation marker. */
    fun stage(cameraId: String, oldRef: String?, newRef: String,
        secret: ByteArray): Boolean {
        require(CameraSecretEnvelope.isValidCameraId(cameraId))
        require(oldRef == null || CameraSecretEnvelope.isValidCameraId(oldRef))
        require(CameraSecretEnvelope.isValidCameraId(newRef))
        if (preferences.contains(pendingKey(cameraId)) || preferences.contains(newRef))
            return false
        val sealed = CameraSecretEnvelope.seal(key(), newRef, secret)
        return preferences.edit()
            .putString(newRef, sealed)
            .putString(pendingKey(cameraId), "${oldRef ?: "-"}|$newRef")
            .commit()
    }

    /** DB camera.credentialRef decides which side of an interrupted change wins. */
    fun finish(cameraId: String, currentRef: String?): Boolean {
        require(CameraSecretEnvelope.isValidCameraId(cameraId))
        val marker = preferences.getString(pendingKey(cameraId), null) ?: return true
        val parts = marker.split('|')
        if (parts.size != 2 ||
            (parts[0] != "-" && !CameraSecretEnvelope.isValidCameraId(parts[0])) ||
            !CameraSecretEnvelope.isValidCameraId(parts[1])) return false
        val oldRef = parts[0]
        val newRef = parts[1]
        val edit = preferences.edit().remove(pendingKey(cameraId))
        return when {
            currentRef == newRef -> {
                if (oldRef != "-" && oldRef != newRef) edit.remove(oldRef)
                edit.commit()
            }
            currentRef == (if (oldRef == "-") null else oldRef) ->
                edit.remove(newRef).commit()
            else -> false
        }
    }

    fun reconcilePending(currentRefs: Map<String, String?>): Boolean {
        val pending = preferences.all.keys.filter { it.startsWith("pending:") }
        return pending.all { key ->
            val cameraId = key.removePrefix("pending:")
            CameraSecretEnvelope.isValidCameraId(cameraId) &&
                finish(cameraId, currentRefs[cameraId])
        }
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

    private fun pendingKey(cameraId: String) = "pending:$cameraId"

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
