package com.example.a_nvr

/** Keeps camera-owned media under its UUID while retiring a saved connection. */
internal object CameraArchiveCoordinator {
    fun archive(database: ANvrDatabase, credentials: CameraCredentialStore,
        cameraId: String, now: Long): String {
        val cameras = database.cameras()
        val before = cameras.find(cameraId) ?: return "NOT_FOUND"
        if (!credentials.reconcilePending(cameras.list().associate {
                it.id to it.credentialRef })) return "CREDENTIAL_RECONCILIATION_REQUIRED"
        if (before.archivedUtc == null) {
            val changed = database.runInTransaction<Int> {
                val updated = cameras.markArchived(cameraId, now)
                if (updated == 1) {
                    cameras.clearCapability(cameraId)
                    cameras.clearPreview(cameraId)
                }
                updated
            }
            if (changed != 1) return "BUSY"
        }
        return if (reconcileArchived(database, credentials)) "ARCHIVED"
            else "CREDENTIAL_CLEANUP_PENDING"
    }

    /** Idempotent after a process death between Room archive and secret deletion. */
    fun reconcileArchived(database: ANvrDatabase,
        credentials: CameraCredentialStore): Boolean {
        val cameras = database.cameras()
        for (camera in cameras.list()) {
            if (camera.archivedUtc == null ||
                (camera.credentialRef == null && camera.host.isEmpty() &&
                    camera.port == 0 && camera.path.isEmpty() &&
                    camera.username.isEmpty())) continue
            val ref = camera.credentialRef
            if (ref != null && (!CameraSecretEnvelope.isValidCameraId(ref) ||
                    !credentials.delete(ref))) return false
            if (cameras.clearArchivedConnection(camera.id) != 1) return false
        }
        return true
    }
}
