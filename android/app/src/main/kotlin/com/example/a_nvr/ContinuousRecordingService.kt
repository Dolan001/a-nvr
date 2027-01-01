package com.example.a_nvr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.StatFs
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.net.Inet4Address
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.min
import kotlin.random.Random
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicLong

/** Early single-camera continuous worker with one RTSP session across keyframe rotations. */
internal class ContinuousRecordingService : Service() {
    companion object {
        const val START = "com.example.a_nvr.CONTINUOUS_START"
        const val STOP = "com.example.a_nvr.CONTINUOUS_STOP"
        const val SNAPSHOT = "com.example.a_nvr.CONTINUOUS_SNAPSHOT"
        const val CAMERA_ID = "cameraId"
        const val IMAGE_ID = "imageId"
        private const val CHANNEL = "continuous_recording"
        private const val NOTIFICATION_ID = 1002
        val activeCameraId = AtomicReference<String?>(null)
        private val activeService = AtomicReference<ContinuousRecordingService?>(null)
        fun measuredProgress(cameraId: String): LongArray? {
            if (activeCameraId.get() != cameraId) return null
            return activeService.get()?.progressSnapshot()
        }
        val activeSnapshotId = AtomicReference<String?>(null)
        val skippedImageIntervals = AtomicLong(0)
        val cameraSetupUpdatePending = AtomicBoolean(false)
        val cameraSetupLock = Any()
    }

    private val stopRequested = AtomicBoolean(false)
    private val handleLock = Any()
    @Volatile private var handle = 0L
    @Volatile private var worker: Thread? = null
    @Volatile private var intervalWorker: Thread? = null

    private fun progressSnapshot(): LongArray? = synchronized(handleLock) {
        if (handle == 0L) null else ContinuousNativeWriter.progress(handle)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            requestStop()
            return START_NOT_STICKY
        }
        val cameraId = intent?.getStringExtra(CAMERA_ID) ?: ""
        if (intent?.action == SNAPSHOT) {
            val imageId = intent.getStringExtra(IMAGE_ID) ?: ""
            if (activeCameraId.get() == cameraId &&
                CameraSecretEnvelope.isValidCameraId(cameraId) &&
                CameraSecretEnvelope.isValidCameraId(imageId) &&
                activeSnapshotId.compareAndSet(null, imageId)) {
                Thread({ captureActiveSnapshot(cameraId, imageId) },
                    "a-nvr-active-image").start()
            }
            return START_NOT_STICKY
        }
        if (intent?.action != START || !CameraSecretEnvelope.isValidCameraId(cameraId)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (cameraSetupUpdatePending.get()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!activeCameraId.compareAndSet(null, cameraId)) return START_NOT_STICKY
        HomeLiveTileRegistry.recorderStarting()
        skippedImageIntervals.set(0)
        try {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "A-NVR recording", NotificationManager.IMPORTANCE_LOW))
            val notification = notification("Connecting to saved camera")
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else startForeground(NOTIFICATION_ID, notification)
            activeService.set(this)
            worker = Thread({ record(cameraId) }, "a-nvr-continuous-worker")
            worker?.start()
        } catch (_: Exception) {
            activeService.compareAndSet(this, null)
            activeCameraId.compareAndSet(cameraId, null)
            HomeLiveTileRegistry.recorderFinished()
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun record(cameraId: String) {
        val database = try { ANvrDatabase.get(applicationContext) }
            catch (_: Exception) {
                activeService.compareAndSet(this, null)
                activeCameraId.compareAndSet(cameraId, null)
                HomeLiveTileRegistry.recorderFinished()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }
        val dao = database.recorder()
        val sessionId = UUID.randomUUID().toString()
        val startedUtc = System.currentTimeMillis()
        var lastDurableEndUtc: Long? = null
        var lastSourceDtsUs: Long? = null
        var lastPublishedSegmentId: String? = null
        var gapPending = true
        var videoMode = true
        var finalCode = "FAILED"
        var secretBytes: ByteArray? = null
        val wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "A-NVR:continuous")
            .apply { setReferenceCounted(false) }
        try {
            val camera = synchronized(cameraSetupLock) {
                database.cameras().find(cameraId)
            }
                ?: throw RecorderFailure("CAMERA_NOT_FOUND")
            val credentialRef = camera.credentialRef
            if (!camera.enabled || credentialRef == null ||
                !CameraSecretEnvelope.isValidCameraId(credentialRef))
                throw RecorderFailure("CAMERA_UNAVAILABLE")
            secretBytes = CameraCredentialStore(applicationContext).load(credentialRef)
                ?: throw RecorderFailure("CREDENTIAL_UNAVAILABLE")
            val password = secretBytes.toString(Charsets.UTF_8)
            secretBytes.fill(0)
            secretBytes = null
            if (!CameraInputPolicy.savedCamera(camera.name, camera.host, camera.port,
                    camera.path, camera.username, password))
                throw RecorderFailure("INVALID_CAMERA_SETUP")
            val policy = dao.policy(cameraId) ?: run {
                val volume = StatFs(filesDir.absolutePath)
                val reserve = RecorderPolicyRules.defaultReserveBytes(volume.totalBytes)
                val quota = RecorderPolicyRules.defaultQuotaBytes(
                    volume.availableBytes, reserve)
                if (quota < 1024L * 1024 * 1024) throw RecorderFailure("STORAGE_LOW")
                RecorderPolicyEntity(cameraId, 60, quota, reserve, null,
                    System.currentTimeMillis()).also { dao.savePolicy(it) }
            }
            if (!RecorderPolicyRules.valid(policy.segmentSeconds, policy.quotaBytes,
                    policy.reserveBytes, policy.retentionDays))
                throw RecorderFailure("INVALID_POLICY")
            CaptureModePolicy.continuousStartError(policy)?.let {
                throw RecorderFailure(it)
            }
            videoMode = policy.videoEnabled
            if (!videoMode) getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, notification("Saving scheduled camera images"))
            val old = dao.intent(cameraId)
            if (!RecorderRecovery.reconcile(cameraId, filesDir, dao))
                throw RecorderFailure("RECOVERY_REQUIRED")
            if (!SnapshotRecovery.reconcile(cameraId, filesDir, database.snapshots()) ||
                !SnapshotRecovery.reconcileDeleting(cameraId, filesDir,
                    database.snapshots()))
                throw RecorderFailure("IMAGE_RECOVERY_REQUIRED")
            database.runInTransaction {
                if (old?.activeSessionId != null) {
                    val previous = dao.session(cameraId, old.activeSessionId)
                    if (previous != null && previous.endedUtc == null) {
                        val evidenceEnd = listOfNotNull(old.lastDurableEndUtc,
                            dao.newestReadySegment(cameraId)?.endUtc).maxOrNull()
                        val gapStart = evidenceEnd ?: old.updatedUtc
                        if (CaptureModePolicy.interruptedVideoOutput(old) &&
                            startedUtc > gapStart) {
                            dao.insertGap(RecordingGapEntity(UUID.randomUUID().toString(),
                                cameraId, previous.id, gapStart, startedUtc,
                                "PROCESS_INTERRUPTED", "UNCERTAIN"))
                        }
                        dao.finishSession(cameraId, previous.id, "INTERRUPTED", startedUtc,
                            startedUtc, evidenceEnd, "PROCESS_INTERRUPTED")
                    }
                }
                dao.insertSession(RecordingSessionEntity(sessionId, cameraId, "CONNECTING",
                    startedUtc, null, null, null, null))
                if (old == null) dao.insertIntent(RecorderIntentEntity(cameraId, true,
                    "CONTINUOUS", "CONNECTING", sessionId, null, null, null, startedUtc))
                else dao.updateIntent(cameraId, true, "CONNECTING", sessionId, null, startedUtc)
            }
            policy.snapshotIntervalSeconds?.takeIf { policy.imageEnabled }?.let { seconds ->
                if (!SnapshotIntervalPolicy.valid(seconds))
                    throw RecorderFailure("INVALID_IMAGE_INTERVAL")
                intervalWorker = Thread({ runImageIntervals(cameraId, seconds) },
                    "a-nvr-image-interval").also { it.start() }
            }
            var failureCount = 0
            while (!stopRequested.get()) {
                wakeLock.acquire((policy.segmentSeconds * 3L + 30L) * 1000L)
                if (!RetentionCoordinator.enforce(cameraId, filesDir, dao,
                        policy.quotaBytes, null, policy.retentionDays,
                        cancelled = stopRequested::get,
                        snapshotDao = database.snapshots())) {
                    if (stopRequested.get()) break
                    throw RecorderFailure("STORAGE_QUOTA_BLOCKED")
                }
                val segment = try {
                    if (handle == 0L) {
                        val localAddress = wifiLocalAddress()
                            ?: throw RecorderFailure("NO_WIFI_ROUTE")
                        val url = "rtsp://${android.net.Uri.encode(camera.username)}:" +
                            "${android.net.Uri.encode(password)}@${camera.host}:${camera.port}${camera.path}"
                        synchronized(handleLock) { handle = ContinuousNativeWriter.create() }
                        val opened = ContinuousNativeWriter.open(handle, url, localAddress)
                        if (opened != 0) throw RecorderFailure(
                            if (opened == -3) "UNSUPPORTED_CODEC" else "RTSP_OPEN_FAILED")
                    }
                    if (!videoMode) {
                        dao.checkpoint(cameraId, "IMAGE_ONLY", System.currentTimeMillis(),
                            null, null, System.currentTimeMillis())
                        val monitored = ContinuousNativeWriter.monitorImages(handle, 30)
                        if (monitored == 3) throw RecorderFailure("SOURCE_INTERRUPTED")
                        if (monitored != 0 && !(monitored == 1 && stopRequested.get()))
                            throw RecorderFailure("IMAGE_MONITOR_FAILED")
                        failureCount = 0
                        continue
                    }
                    writeOneSegment(cameraId, sessionId, lastDurableEndUtc, policy)
                } catch (failure: RecorderFailure) {
                    closeNative()
                    gapPending = videoMode
                    lastSourceDtsUs = null
                    if (stopRequested.get()) break
                    if (failure.code in setOf("STORAGE_LOW", "VALIDATION_FAILED",
                            "UNSUPPORTED_CODEC", "NATIVE_UNAVAILABLE", "FINALIZE_FAILED",
                            "DB_STATE_FAILED")) throw failure
                    failureCount = min(failureCount + 1, 6)
                    dao.checkpoint(cameraId, "RECONNECT_WAIT", System.currentTimeMillis(),
                        lastDurableEndUtc, failure.code, System.currentTimeMillis())
                    val delayMs = min(30_000L, (1L shl (failureCount - 1)) * 1000L) +
                        Random.nextLong(0, 501)
                    try { Thread.sleep(delayMs) } catch (_: InterruptedException) { }
                    continue
                }
                failureCount = 0
                val previousEnd = lastDurableEndUtc ?: startedUtc
                val priorDts = lastSourceDtsUs ?: Long.MIN_VALUE
                val sourceDiscontinuity = !gapPending && priorDts != Long.MIN_VALUE &&
                    segment.firstSourceDtsUs != Long.MIN_VALUE &&
                    segment.firstSourceDtsUs - priorDts > 500_000L
                if (ContinuousBoundaryPolicy.hasGap(gapPending, previousEnd,
                        segment.startUtc, priorDts, segment.firstSourceDtsUs)) {
                    dao.insertGap(RecordingGapEntity(UUID.randomUUID().toString(), cameraId,
                        sessionId, previousEnd, segment.startUtc,
                        if (lastDurableEndUtc == null) "CONNECTING" else
                            if (gapPending) "RECONNECT" else "SOURCE_DISCONTINUITY",
                        if (sourceDiscontinuity) "SOURCE_DTS" else "RECEIPT_TIME"))
                }
                if (!gapPending && lastPublishedSegmentId != null) {
                    val delta = if (priorDts == Long.MIN_VALUE ||
                        segment.firstSourceDtsUs == Long.MIN_VALUE) null
                        else segment.firstSourceDtsUs - priorDts
                    dao.insertBoundary(RecordingBoundaryEntity(UUID.randomUUID().toString(),
                        cameraId, sessionId, lastPublishedSegmentId, segment.id, delta,
                        if (delta == null) "UNVERIFIED" else
                            if (sourceDiscontinuity) "DISCONTINUITY" else "CONTIGUOUS",
                        System.currentTimeMillis()))
                }
                gapPending = segment.nativeResult == 2 || segment.nativeResult == 3
                if (gapPending) closeNative()
                lastSourceDtsUs = if (gapPending ||
                    segment.lastSourceDtsUs == Long.MIN_VALUE) null
                    else segment.lastSourceDtsUs
                lastDurableEndUtc = segment.endUtc
                lastPublishedSegmentId = segment.id
                dao.checkpoint(cameraId, "RECORDING", System.currentTimeMillis(),
                    lastDurableEndUtc, null, System.currentTimeMillis())
                if (!stopRequested.get() &&
                    !RetentionCoordinator.enforce(cameraId, filesDir, dao,
                        policy.quotaBytes, segment.id, policy.retentionDays,
                        cancelled = stopRequested::get,
                        snapshotDao = database.snapshots())) {
                    if (stopRequested.get()) break
                    throw RecorderFailure("STORAGE_QUOTA_BLOCKED")
                }
            }
            finalCode = if (stopRequested.get()) "STOPPED" else "FAILED"
        } catch (failure: RecorderFailure) {
            finalCode = failure.code
        } catch (_: UnsatisfiedLinkError) {
            finalCode = "NATIVE_UNAVAILABLE"
        } catch (_: Exception) {
            finalCode = "FAILED"
        } finally {
            secretBytes?.fill(0)
            intervalWorker?.interrupt()
            closeNative()
            try { intervalWorker?.join(15_000) } catch (_: InterruptedException) { }
            intervalWorker = null
            if (wakeLock.isHeld) wakeLock.release()
            try {
                database.runInTransaction {
                    val now = System.currentTimeMillis()
                    val gapStart = lastDurableEndUtc ?: startedUtc
                    if (videoMode && (finalCode != "STOPPED" || gapPending) && now > gapStart &&
                        dao.session(cameraId, sessionId) != null) {
                        dao.insertGap(RecordingGapEntity(UUID.randomUUID().toString(), cameraId,
                            sessionId, gapStart, now,
                            if (finalCode == "STOPPED") "STOPPED_DURING_OUTAGE" else finalCode,
                            "RECEIPT_TIME"))
                    }
                    if (dao.session(cameraId, sessionId) != null)
                        dao.finishSession(cameraId, sessionId, finalCode, now, now,
                            lastDurableEndUtc, if (finalCode == "STOPPED") null else finalCode)
                    if (dao.intent(cameraId) != null)
                        dao.updateIntent(cameraId, false, finalCode, null,
                            if (finalCode == "STOPPED") null else finalCode, now)
                }
            } catch (_: Exception) { }
            activeService.compareAndSet(this, null)
            activeCameraId.compareAndSet(cameraId, null)
            HomeLiveTileRegistry.recorderFinished()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private data class Published(val id: String, val startUtc: Long, val endUtc: Long,
        val firstSourceDtsUs: Long, val lastSourceDtsUs: Long, val nativeResult: Int)

    private fun writeOneSegment(cameraId: String, sessionId: String,
        lastDurableEndUtc: Long?, policy: RecorderPolicyEntity): Published {
        val root = File(filesDir, "media/v1/$cameraId/video")
        val now = java.time.Instant.now().atZone(java.time.ZoneOffset.UTC)
        val directory = File(root, "%04d/%02d/%02d".format(java.util.Locale.ROOT,
            now.year, now.monthValue, now.dayOfMonth))
        if (!directory.exists() && !directory.mkdirs()) throw RecorderFailure("STORAGE_LOW")
        if (StatFs(directory.absolutePath).availableBytes < policy.reserveBytes)
            throw RecorderFailure("STORAGE_LOW")
        val id = UUID.randomUUID().toString()
        val base = "${System.currentTimeMillis()}_$id.mkv"
        val part = File(directory, "$base.part")
        val final = File(directory, base)
        val relativePart = part.relativeTo(filesDir).path
        val dao = ANvrDatabase.get(applicationContext).recorder()
        dao.insertSegment(RecordingSegmentEntity(id, cameraId, sessionId, relativePart,
            "WRITING", System.currentTimeMillis(), null, null, 0, "H264", "LIVE_RTSP", "UNCERTAIN", false,
            System.currentTimeMillis(), null))
        dao.checkpoint(cameraId, "WRITING_UNVERIFIED", System.currentTimeMillis(),
            lastDurableEndUtc, null, System.currentTimeMillis())
        var nativeResult = -1
        var stats: LongArray? = null
        try {
            if (!stopRequested.get()) {
                nativeResult = ContinuousNativeWriter.writeSegment(handle, part.absolutePath,
                    policy.segmentSeconds, policy.reserveBytes)
                stats = ContinuousNativeWriter.stats(handle)
            }
        } catch (_: UnsatisfiedLinkError) {
            dao.quarantine(cameraId, id, if (part.isFile) part.length() else 0,
                "NATIVE_UNAVAILABLE")
            throw RecorderFailure("NATIVE_UNAVAILABLE")
        } catch (_: Exception) { }
        val bytes = if (part.isFile) part.length() else 0L
        if (!SegmentEvidencePolicy.plausibleContinuousSegment(nativeResult, stats, bytes,
                policy.segmentSeconds) ||
            !SegmentFirstFrameValidator.check(part)) {
            dao.quarantine(cameraId, id, bytes, "VALIDATION_FAILED")
            throw RecorderFailure(when (nativeResult) {
                -3 -> "UNSUPPORTED_CODEC"
                -6 -> "RTSP_OPEN_FAILED"
                -9 -> "SHORT_CAPTURE"
                -11 -> "STORAGE_LOW"
                3 -> "SOURCE_INTERRUPTED"
                else -> "VALIDATION_FAILED"
            })
        }
        val evidence = stats!!
        val startUtc = evidence[0]
        val endUtc = evidence[1]
        if (dao.markFinalizing(cameraId, id, startUtc, endUtc, evidence[2] / 1000, bytes) != 1)
            throw RecorderFailure("DB_STATE_FAILED")
        try {
            Files.move(part.toPath(), final.toPath(), StandardCopyOption.ATOMIC_MOVE)
            val fd = Os.open(directory.absolutePath, OsConstants.O_RDONLY, 0)
            try { Os.fsync(fd) } finally { Os.close(fd) }
            if (dao.markReady(cameraId, id, final.relativeTo(filesDir).path) != 1)
                throw RecorderFailure("DB_STATE_FAILED")
        } catch (_: Exception) {
            dao.quarantine(cameraId, id, bytes, "FINALIZE_FAILED")
            throw RecorderFailure("FINALIZE_FAILED")
        }
        return Published(id, startUtc, endUtc, evidence[4], evidence[5], nativeResult)
    }

    private fun closeNative() {
        synchronized(handleLock) {
            if (handle != 0L) {
                ContinuousNativeWriter.destroy(handle)
                handle = 0L
            }
        }
    }

    private fun captureActiveSnapshot(cameraId: String, imageId: String,
        reason: String = "MANUAL") {
        var inserted = false
        var resultCode = "SNAPSHOT_FAILED"
        try {
            val database = ANvrDatabase.get(applicationContext)
            val dao = database.snapshots()
            if (!SnapshotRecovery.reconcile(cameraId, filesDir, dao))
                throw RecorderFailure("RECOVERY_REQUIRED")
            val now = System.currentTimeMillis()
            val day = SimpleDateFormat("yyyy/MM/dd", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date(now))
            val relative = "media/v1/$cameraId/image/$day/${now}_$imageId.jpg.part"
            val part = SnapshotRecovery.owned(cameraId, filesDir, relative, true)
                ?: throw RecorderFailure("PATH_INVALID")
            dao.insert(SnapshotEntity(imageId, cameraId,
                database.recorder().intent(cameraId)?.activeSessionId,
                relative, "WRITING", now, 0, 0, 0, false,
                "LIVE_RECORDER", now, null, reason))
            inserted = true
            if (stopRequested.get() || activeCameraId.get() != cameraId)
                throw RecorderFailure("RECORDER_NOT_ACTIVE")
            val recordingPolicy = database.recorder().policy(cameraId)
            val storage = StatFs(filesDir.absolutePath)
            val reserve = recordingPolicy?.reserveBytes ?:
                RecorderPolicyRules.defaultReserveBytes(storage.totalBytes)
            val quota = recordingPolicy?.quotaBytes ?:
                RecorderPolicyRules.defaultQuotaBytes(storage.availableBytes, reserve)
            if (storage.availableBytes < reserve + 8_388_608 ||
                database.recorder().ownedBytes(cameraId) + dao.ownedBytes(cameraId) +
                8_388_608 > quota) throw RecorderFailure("STORAGE_QUOTA_BLOCKED")
            if (!part.parentFile!!.isDirectory && !part.parentFile!!.mkdirs())
                throw RecorderFailure("STORAGE_UNAVAILABLE")
            val accepted = synchronized(handleLock) {
                if (handle == 0L) -1
                else ContinuousNativeWriter.requestSnapshot(handle, part.absolutePath)
            }
            if (accepted != 0) throw RecorderFailure("RECORDER_SOURCE_NOT_READY")
            var native: LongArray? = null
            val deadline = android.os.SystemClock.elapsedRealtime() + 12_000L
            while (!stopRequested.get() &&
                android.os.SystemClock.elapsedRealtime() < deadline) {
                native = synchronized(handleLock) {
                    if (handle == 0L) null
                    else ContinuousNativeWriter.snapshotResult(handle)
                }
                if (native == null) throw RecorderFailure("RECORDER_SOURCE_LOST")
                if (native.size != 5) throw RecorderFailure("NATIVE_UNAVAILABLE")
                if (native[0] != 0L) break
                try { Thread.sleep(100) } catch (_: InterruptedException) {
                    throw RecorderFailure("CANCELLED")
                }
            }
            if (stopRequested.get()) throw RecorderFailure("CANCELLED")
            if (native == null || native[0] != 1L)
                throw RecorderFailure(if (native == null || native[0] == 0L)
                    "KEYFRAME_TIMEOUT" else "JPEG_CAPTURE_FAILED")
            val width = native[1].toInt()
            val height = native[2].toInt()
            val capturedUtc = native[3]
            val bytes = native[4]
            if (!SnapshotRecovery.valid(part, width, height, bytes))
                throw RecorderFailure("JPEG_VALIDATION_FAILED")
            if (dao.finalizing(cameraId, imageId, capturedUtc, bytes, width, height) != 1)
                throw RecorderFailure("DB_STATE_FAILED")
            val final = File(part.path.removeSuffix(".part"))
            Files.move(part.toPath(), final.toPath(), StandardCopyOption.ATOMIC_MOVE)
            SnapshotRecovery.syncDirectory(final.parentFile!!)
            if (dao.ready(cameraId, imageId,
                    final.relativeTo(filesDir.canonicalFile).path) != 1)
                throw RecorderFailure("DB_STATE_FAILED")
            resultCode = "READY"
        } catch (failure: RecorderFailure) {
            resultCode = failure.code
        } catch (_: Exception) {
            resultCode = "SNAPSHOT_FAILED"
        } finally {
            if (inserted && resultCode != "READY") try {
                ANvrDatabase.get(applicationContext).snapshots()
                    .quarantine(cameraId, imageId, resultCode)
            } catch (_: Exception) { }
            activeSnapshotId.compareAndSet(imageId, null)
        }
    }

    private fun runImageIntervals(cameraId: String, seconds: Int) {
        val periodMs = seconds * 1000L
        var nextTick = android.os.SystemClock.elapsedRealtime() + periodMs
        while (!stopRequested.get()) {
            val remaining = nextTick - android.os.SystemClock.elapsedRealtime()
            if (remaining > 0) try { Thread.sleep(remaining) }
                catch (_: InterruptedException) { break }
            if (stopRequested.get()) break
            val imageId = UUID.randomUUID().toString()
            val streamReady = synchronized(handleLock) { handle != 0L }
            if (activeCameraId.get() == cameraId && streamReady &&
                activeSnapshotId.compareAndSet(null, imageId)) {
                captureActiveSnapshot(cameraId, imageId, "INTERVAL")
            } else skippedImageIntervals.incrementAndGet()
            val now = android.os.SystemClock.elapsedRealtime()
            if (nextTick + periodMs <= now) {
                skippedImageIntervals.addAndGet((now - nextTick) / periodMs)
                nextTick = now + periodMs
            } else nextTick += periodMs
        }
    }

    private fun wifiLocalAddress(): String? {
        val manager = getSystemService(ConnectivityManager::class.java)
        return manager.allNetworks.firstNotNullOfOrNull { network ->
            val capabilities = manager.getNetworkCapabilities(network)
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) null
            else manager.getLinkProperties(network)?.linkAddresses
                ?.mapNotNull { it.address as? Inet4Address }
                ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?.hostAddress
        }
    }

    private fun requestStop() {
        stopRequested.set(true)
        intervalWorker?.interrupt()
        val cameraId = activeCameraId.get()
        if (cameraId != null) Thread({
            try {
                ANvrDatabase.get(applicationContext).recorder().updateIntent(cameraId, false,
                    "STOPPING", null, null, System.currentTimeMillis())
            } catch (_: Exception) { }
            synchronized(handleLock) {
                if (handle != 0L) ContinuousNativeWriter.cancel(handle)
            }
            worker?.interrupt()
        }, "a-nvr-continuous-stop").start()
        else stopSelf()
    }

    private fun notification(message: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2,
            Intent(this, ContinuousRecordingService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("A-NVR capture")
            .setContentText(message)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stop)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopRequested.set(true)
        intervalWorker?.interrupt()
        synchronized(handleLock) {
            if (handle != 0L) ContinuousNativeWriter.cancel(handle)
        }
        worker?.interrupt()
        super.onDestroy()
    }

    private class RecorderFailure(val code: String) : Exception()
}
