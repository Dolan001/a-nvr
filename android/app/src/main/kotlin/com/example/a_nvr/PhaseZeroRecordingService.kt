package com.example.a_nvr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import java.net.Inet4Address
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CopyOnWriteArraySet

/** A single, bounded Phase 0 experiment. It never publishes a media file as healthy. */
class PhaseZeroRecordingService : Service() {
    data class Request(val host: String, val port: Int, val path: String,
                       val username: String, val password: String, val routeMode: String,
                       val durationSeconds: Int, val savedCameraId: String? = null)

    companion object {
        const val START = "com.example.a_nvr.PHASE0_START"
        const val STOP = "com.example.a_nvr.PHASE0_STOP"
        private const val CHANNEL = "phase0_capture"
        private const val NOTIFICATION_ID = 1001
        val pending = AtomicReference<Request?>(null)
        val state = AtomicReference("IDLE")
        private val serviceActive = AtomicBoolean(false)
        private var statePrefs: SharedPreferences? = null
        private val stateListeners = CopyOnWriteArraySet<(String) -> Unit>()
        private val mainHandler = Handler(Looper.getMainLooper())

        @Synchronized
        fun initializeState(context: Context) {
            if (statePrefs != null) return
            val prefs = context.applicationContext.getSharedPreferences("phase0_state", Context.MODE_PRIVATE)
            val saved = prefs.getString("state", null)
            val restored = PhaseZeroStatePolicy.afterProcessRestart(saved)
            state.set(restored)
            statePrefs = prefs
            if (restored != saved) prefs.edit().putString("state", restored).apply()
        }

        fun publishState(value: String) {
            state.set(value)
            statePrefs?.edit()?.putString("state", value)?.apply()
            mainHandler.post { stateListeners.forEach { it(value) } }
        }

        private fun publishMetadataVerifiedClip(fileName: String) {
            if (PhaseZeroClipSelection.playableName("CONTAINER_METADATA_OK", fileName) == null ||
                statePrefs?.edit()?.putString("state", "CONTAINER_METADATA_OK")
                    ?.putString("verified_clip", fileName)?.commit() != true) {
                publishState("STORAGE_ERROR")
                return
            }
            state.set("CONTAINER_METADATA_OK")
            mainHandler.post { stateListeners.forEach { it("CONTAINER_METADATA_OK") } }
        }

        fun reconciledState(): String {
            val current = state.get()
            val reconciled = PhaseZeroStatePolicy.whenServiceAbsent(current, serviceActive.get())
            if (reconciled != current) publishState(reconciled)
            return reconciled
        }

        fun addStateListener(listener: (String) -> Unit) {
            stateListeners.add(listener)
            mainHandler.post { if (stateListeners.contains(listener)) listener(state.get()) }
        }

        fun removeStateListener(listener: (String) -> Unit) {
            stateListeners.remove(listener)
        }
    }

    private var connectivity: ConnectivityManager? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var handle = 0L
    private val nativeLock = Any()
    private val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
    private val explicitStop = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        initializeState(this)
        serviceActive.set(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            explicitStop.set(true)
            cancelled.set(true)
            pending.set(null)
            synchronized(nativeLock) { if (handle != 0L) NativeWriter.cancel(handle) }
            publishState("STOPPING")
            if (worker == null) {
                publishState("STOPPED")
                finish()
            }
            return START_NOT_STICKY
        }
        val request = pending.getAndSet(null)
        if (intent?.action == START && request == null &&
            (worker != null || PhaseZeroStatePolicy.isTransient(state.get()))) {
            return START_NOT_STICKY
        }
        if (intent?.action != START || request == null || worker != null) {
            publishState("FAILED")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "A-NVR capture test",
                NotificationManager.IMPORTANCE_LOW))
            val notification = notification("Connecting to local camera")
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            publishState("CONNECTING")
            if (request.routeMode == "PHONE_HOTSPOT") {
                worker = Thread({
                    val localAddress = try {
                        PhaseZeroHotspotRoute.localAddress(applicationContext, request.host)
                    } catch (_: Exception) {
                        null
                    }
                    if (localAddress == null) {
                        publishState(if (cancelled.get()) "STOPPED" else "HOTSPOT_ROUTE_UNAVAILABLE")
                        finish()
                    } else {
                        runWriter(request, localAddress)
                    }
                }, "a-nvr-phase0-hotspot-writer")
                worker?.start()
                return START_NOT_STICKY
            }
            val cm = getSystemService(ConnectivityManager::class.java)
            connectivity = cm
            val networkRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (cancelled.get() || worker != null) return
                    val localAddress = cm.getLinkProperties(network)?.linkAddresses
                        ?.mapNotNull { it.address as? Inet4Address }
                        ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                        ?.hostAddress
                    if (localAddress == null) {
                        publishState("NO_ROUTE")
                        finish()
                        return
                    }
                    worker = Thread({ runWriter(request, localAddress) }, "a-nvr-phase0-writer")
                    worker?.start()
                }
                override fun onUnavailable() {
                    publishState("NO_ROUTE")
                    finish()
                }
            }
            callback = networkCallback
            cm.requestNetwork(networkRequest, networkCallback, 10_000)
        } catch (_: SecurityException) {
            publishState("PERMISSION_DENIED")
            finish()
        } catch (_: RuntimeException) {
            publishState("FAILED")
            finish()
        }
        return START_NOT_STICKY
    }

    private fun runWriter(request: Request, localAddress: String) {
        val power = getSystemService(PowerManager::class.java)
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "A-NVR:phase0")
        wakeLock?.acquire((request.durationSeconds + 60) * 1000L)
        val directory = java.io.File(filesDir, "phase0")
        if (!directory.exists() && !directory.mkdirs()) {
            publishState("STORAGE_ERROR")
            finish()
            return
        }
        try {
            val minimumFree = (768L + 1024L) * 1024L * 1024L
            if (StatFs(directory.absolutePath).availableBytes < minimumFree) {
                publishState("STORAGE_LOW")
                finish()
                return
            }
        } catch (_: Exception) {
            publishState("STORAGE_ERROR")
            finish()
            return
        }
        val selected = if (request.savedCameraId == null) request else
            loadSavedRequest(request.savedCameraId, request.durationSeconds)
        if (selected == null) {
            publishState("SAVED_CAMERA_UNAVAILABLE")
            finish()
            return
        }
        val output = java.io.File(directory, "${UUID.randomUUID()}.mkv.part")
        val userInfo = if (selected.username.isEmpty()) "" else
            "${android.net.Uri.encode(selected.username)}:${android.net.Uri.encode(selected.password)}@"
        val url = "rtsp://$userInfo${selected.host}:${selected.port}${selected.path}"
        try {
            synchronized(nativeLock) { handle = NativeWriter.create() }
            if (cancelled.get()) {
                publishState("STOPPED")
                return
            }
            publishState("RUNNING_UNVERIFIED")
            val result = NativeWriter.run(handle, url, localAddress,
                output.absolutePath, request.durationSeconds)
            val terminal = when {
                cancelled.get() -> if (explicitStop.get()) "STOPPED" else "INTERRUPTED"
                result == 0 && PhaseZeroClipProbe.check(output) -> "CONTAINER_METADATA_OK"
                result == 0 -> "CONTAINER_PROBE_FAILED"
                result == -3 -> "UNSUPPORTED_CODEC"
                result == -6 -> "RTSP_OPEN_FAILED"
                result == -7 -> "STREAM_INFO_FAILED"
                result == -8 -> "NO_VIDEO_PACKETS"
                result == -9 -> "SHORT_CAPTURE"
                result == -10 -> "FILE_LIMIT_REACHED"
                result == -11 -> "STORAGE_LOW"
                else -> "CAPTURE_FAILED"
            }
            if (terminal == "CONTAINER_METADATA_OK") publishMetadataVerifiedClip(output.name)
            else publishState(terminal)
        } catch (_: UnsatisfiedLinkError) {
            publishState("NATIVE_UNAVAILABLE")
        } catch (_: Exception) {
            publishState(when {
                explicitStop.get() -> "STOPPED"
                cancelled.get() -> "INTERRUPTED"
                else -> "CAPTURE_FAILED"
            })
        } finally {
            publishState(PhaseZeroStatePolicy.afterWorkerExit(state.get(), explicitStop.get()))
            synchronized(nativeLock) {
                if (handle != 0L) {
                    NativeWriter.destroy(handle)
                    handle = 0L
                }
            }
            finish()
        }
    }

    private fun loadSavedRequest(cameraId: String, durationSeconds: Int): Request? = try {
        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) null
        else {
            val camera = ANvrDatabase.get(applicationContext).cameras().find(cameraId)
            val credentialRef = camera?.credentialRef
            if (camera == null || !camera.enabled || credentialRef == null ||
                !CameraSecretEnvelope.isValidCameraId(credentialRef)) null
            else {
                val secret = CameraCredentialStore(applicationContext).load(credentialRef)
                if (secret == null || secret.isEmpty()) null
                else try {
                    val password = secret.toString(Charsets.UTF_8)
                    if (!CameraInputPolicy.savedCamera(camera.name, camera.host,
                            camera.port, camera.path, camera.username, password)) null
                    else Request(camera.host, camera.port, camera.path, camera.username,
                        password, "WIFI_LAN", durationSeconds)
                } finally { secret.fill(0) }
            }
        }
    } catch (_: Exception) { null }

    private fun notification(message: String): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1,
            Intent(this, PhaseZeroRecordingService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("A-NVR capture test")
            .setContentText(message)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stop)
            .setOngoing(true)
            .build()
    }

    private fun finish() {
        callback?.let { networkCallback ->
            try { connectivity?.unregisterNetworkCallback(networkCallback) } catch (_: RuntimeException) { }
        }
        callback = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serviceActive.set(false)
        cancelled.set(true)
        synchronized(nativeLock) { if (handle != 0L) NativeWriter.cancel(handle) }
        publishState(PhaseZeroStatePolicy.afterWorkerExit(state.get(), explicitStop.get()))
        callback?.let { try { connectivity?.unregisterNetworkCallback(it) } catch (_: RuntimeException) { } }
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }
}
