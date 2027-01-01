package com.example.a_nvr

/** Camera-scoped native/Room health snapshot. Unknown observations stay null. */
internal object RecorderStateSnapshot {
    fun read(database: ANvrDatabase, cameraId: String): Map<String, Any?>? {
        if (database.cameras().find(cameraId) == null) return null
        val dao = database.recorder()
        val intent = dao.intent(cameraId)
        val running = ContinuousRecordingService.activeCameraId.get() == cameraId
        val transient = setOf("CONNECTING", "WRITING_UNVERIFIED", "RECONNECT_WAIT",
            "RECORDING", "IMAGE_ONLY", "STOPPING")
        val state = if (running && intent == null) "CONNECTING"
            else if (!running && intent?.state in transient) "INTERRUPTED"
            else intent?.state ?: "IDLE"
        val progress = ContinuousRecordingService.measuredProgress(cameraId)
        val latestSession = dao.latestSession(cameraId)
        val openGap = latestSession?.let { dao.openGap(cameraId, it.id) }
        val gap = openGap?.let { mapOf<String, Any?>(
            "startUtc" to it.startUtc, "endUtc" to it.endUtc,
            "reason" to (it.reason.takeIf { reason ->
                reason.matches(Regex("[A-Z0-9_]{1,64}")) } ?: "OTHER")) }
        val error = intent?.lastErrorCode?.takeIf {
            it.matches(Regex("[A-Z0-9_]{1,64}")) } ?: if (intent?.lastErrorCode != null)
                "OTHER" else null
        return mapOf(
            "cameraId" to cameraId,
            "state" to state,
            "desired" to (intent?.desired ?: false),
            "active" to running,
            "mode" to (dao.policy(cameraId)?.mode ?: "CONTINUOUS"),
            "lastPacketUtc" to progress?.getOrNull(0)?.takeIf { it > 0L },
            "lastWriteUtc" to progress?.getOrNull(1)?.takeIf { it > 0L },
            "lastDurableEndUtc" to intent?.lastDurableEndUtc,
            "lastErrorCode" to error,
            "gap" to gap,
            "lanReachability" to "UNKNOWN",
            "wanValidation" to "UNKNOWN",
            "routeKind" to if (running) "WIFI" else "UNKNOWN",
        )
    }
}
