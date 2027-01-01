package com.example.a_nvr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.StatFs
import android.net.Uri
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicReference

/** User-started one-shot JPEG service. The Flutter Activity never owns capture. */
internal class SnapshotCaptureService : Service() {
    companion object {
        const val START = "com.example.a_nvr.SNAPSHOT_START"
        const val CAMERA_ID = "cameraId"
        const val IMAGE_ID = "imageId"
        val activeImageId = AtomicReference<String?>(null)
        private const val CHANNEL = "snapshot_capture"
        private const val NOTIFICATION_ID = 1003
    }

    private val handleLock = Any()
    @Volatile private var handle = 0L
    @Volatile private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val cameraId = intent?.getStringExtra(CAMERA_ID) ?: ""
        val imageId = intent?.getStringExtra(IMAGE_ID) ?: ""
        if (intent?.action != START || !CameraSecretEnvelope.isValidCameraId(cameraId) ||
            !CameraSecretEnvelope.isValidCameraId(imageId) ||
            !activeImageId.compareAndSet(null, imageId)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        try {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "A-NVR image capture",
                    NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(this, 0,
                Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("A-NVR image capture")
                .setContentText("Saving one local camera image")
                .setContentIntent(open)
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            else startForeground(NOTIFICATION_ID, notification)
            worker = Thread({ captureOne(cameraId, imageId) },
                "a-nvr-snapshot-worker").also { it.start() }
        } catch (_: Exception) {
            activeImageId.compareAndSet(imageId, null)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun captureOne(cameraId: String, imageId: String) {
        var secret: ByteArray? = null
        var inserted = false
        var failure = "SNAPSHOT_FAILED"
        try {
            val database = ANvrDatabase.get(applicationContext)
            val dao = database.snapshots()
            if (!SnapshotRecovery.reconcile(cameraId, filesDir, dao))
                throw SnapshotFailure("RECOVERY_REQUIRED")
            val now = System.currentTimeMillis()
            val day = SimpleDateFormat("yyyy/MM/dd", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date(now))
            val relative = "media/v1/$cameraId/image/$day/${now}_$imageId.jpg.part"
            if (!OwnedMediaPathPolicy.imagePath(cameraId, relative, true))
                throw SnapshotFailure("PATH_INVALID")
            dao.insert(SnapshotEntity(imageId, cameraId, null, relative, "WRITING",
                now, 0, 0, 0, false, "LIVE_RTSP", now, null, "MANUAL"))
            inserted = true
            if (ContinuousRecordingService.activeCameraId.get() != null)
                throw SnapshotFailure("RECORDER_ACTIVE")
            val camera = synchronized(ContinuousRecordingService.cameraSetupLock) {
                database.cameras().find(cameraId)
            } ?: throw SnapshotFailure("CAMERA_NOT_FOUND")
            val ref = camera.credentialRef
            if (!camera.enabled || ref == null ||
                !CameraSecretEnvelope.isValidCameraId(ref))
                throw SnapshotFailure("CAMERA_UNAVAILABLE")
            secret = CameraCredentialStore(applicationContext).load(ref)
                ?: throw SnapshotFailure("CREDENTIAL_UNAVAILABLE")
            val password = secret.toString(Charsets.UTF_8)
            secret.fill(0)
            secret = null
            if (!CameraInputPolicy.savedCamera(camera.name, camera.host, camera.port,
                    camera.path, camera.username, password))
                throw SnapshotFailure("INVALID_CAMERA_SETUP")
            val route = wifiAddressFor(camera.host) ?: throw SnapshotFailure("NO_WIFI_ROUTE")
            val recordingPolicy = database.recorder().policy(cameraId)
            val storage = StatFs(filesDir.absolutePath)
            val reserve = recordingPolicy?.reserveBytes ?:
                RecorderPolicyRules.defaultReserveBytes(storage.totalBytes)
            val quota = recordingPolicy?.quotaBytes ?:
                RecorderPolicyRules.defaultQuotaBytes(storage.availableBytes, reserve)
            if (storage.availableBytes < reserve + 8_388_608 ||
                database.recorder().ownedBytes(cameraId) + dao.ownedBytes(cameraId) +
                8_388_608 > quota) throw SnapshotFailure("STORAGE_QUOTA_BLOCKED")
            val part = SnapshotRecovery.owned(cameraId, filesDir, relative, true)
                ?: throw SnapshotFailure("PATH_INVALID")
            if (!part.parentFile!!.isDirectory && !part.parentFile!!.mkdirs())
                throw SnapshotFailure("STORAGE_UNAVAILABLE")
            val url = "rtsp://${Uri.encode(camera.username)}:${Uri.encode(password)}" +
                "@${camera.host}:${camera.port}${camera.path}"
            synchronized(handleLock) { handle = SnapshotNative.create() }
            val result = SnapshotNative.capture(handle, url, route, part.absolutePath)
                ?: throw SnapshotFailure("NATIVE_UNAVAILABLE")
            if (result.size != 5 || result[0] != 0L)
                throw SnapshotFailure(when (result.getOrNull(0)) {
                    -3L -> "RTSP_OPEN_FAILED"
                    -4L -> "UNSUPPORTED_CODEC"
                    -5L -> "DECODE_FAILED"
                    -6L -> "JPEG_ENCODE_FAILED"
                    -7L -> "CANCELLED"
                    -8L -> "WRITE_FAILED"
                    else -> "SNAPSHOT_FAILED"
                })
            val width = result[1].toInt()
            val height = result[2].toInt()
            val capturedUtc = result[3]
            val bytes = result[4]
            if (!SnapshotRecovery.valid(part, width, height, bytes))
                throw SnapshotFailure("JPEG_VALIDATION_FAILED")
            if (dao.finalizing(cameraId, imageId, capturedUtc, bytes, width, height) != 1)
                throw SnapshotFailure("DB_STATE_FAILED")
            val final = File(part.path.removeSuffix(".part"))
            Files.move(part.toPath(), final.toPath(), StandardCopyOption.ATOMIC_MOVE)
            SnapshotRecovery.syncDirectory(final.parentFile!!)
            if (dao.ready(cameraId, imageId,
                    final.relativeTo(filesDir.canonicalFile).path) != 1)
                throw SnapshotFailure("DB_STATE_FAILED")
            failure = "READY"
        } catch (problem: SnapshotFailure) {
            failure = problem.code
        } catch (_: Exception) {
            failure = "SNAPSHOT_FAILED"
        } finally {
            secret?.fill(0)
            synchronized(handleLock) {
                if (handle != 0L) SnapshotNative.destroy(handle)
                handle = 0L
            }
            if (inserted && failure != "READY") try {
                ANvrDatabase.get(applicationContext).snapshots()
                    .quarantine(cameraId, imageId, failure)
            } catch (_: Exception) { }
            activeImageId.compareAndSet(imageId, null)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun wifiAddressFor(host: String): String? {
        val remote = InetAddress.getByName(host) as? Inet4Address ?: return null
        val manager = getSystemService(ConnectivityManager::class.java)
        return manager.allNetworks.firstNotNullOfOrNull { network ->
            if (manager.getNetworkCapabilities(network)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) null
            else manager.getLinkProperties(network)?.linkAddresses?.firstNotNullOfOrNull { link ->
                val local = link.address as? Inet4Address
                if (local != null && PhaseZeroIpv4Subnet.matches(local.address,
                        remote.address, link.prefixLength)) local.hostAddress else null
            }
        }
    }

    override fun onDestroy() {
        synchronized(handleLock) {
            if (handle != 0L) SnapshotNative.cancel(handle)
        }
        worker?.interrupt()
        super.onDestroy()
    }

    private class SnapshotFailure(val code: String) : Exception()
}
