package com.example.a_nvr

import android.app.Activity
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicBoolean

/** Visible-only Phase 0 live RTSP probe. It never controls the recording service. */
class PhaseZeroLiveActivity : Activity() {
    data class Request(val host: String, val port: Int, val path: String,
                       val username: String, val password: String,
                       val concurrentTest: Boolean,
                       val savedCameraId: String? = null,
                       val connectionUpdatedUtc: Long? = null,
                       val baselineReadyCount: Int? = null,
                       val baselineSessionId: String? = null)

    companion object {
        val pending = AtomicReference<Request?>(null)
        val pendingSavedCameraId = AtomicReference<String?>(null)
        val pendingConcurrentCameraId = AtomicReference<String?>(null)
        val savedFirstFrameRendered = AtomicBoolean(false)
        val concurrentPreviewVerified = AtomicBoolean(false)
        val concurrentPreviewFrameRendered = AtomicBoolean(false)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var firstFrame = false
    private val verificationCancelled = AtomicBoolean(false)
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (16 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }
        val header = TextView(this).apply {
            text = "A-NVR 60-second live view test"
        }
        layout.addView(header)
        status = TextView(this).apply { text = "Checking local Wi-Fi route…" }
        layout.addView(status)
        val view = PlayerView(this).apply { useController = false }
        playerView = view
        layout.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (300 * resources.displayMetrics.density).toInt()))
        val close = Button(this).apply {
            text = "Close live test"
            setOnClickListener { finish() }
        }
        layout.addView(close)
        setContentView(layout)

        val concurrentCameraId = pendingConcurrentCameraId.getAndSet(null)
        if (concurrentCameraId != null) {
            concurrentPreviewVerified.set(false)
            concurrentPreviewFrameRendered.set(false)
            header.text = "A-NVR concurrent preview check"
            status.text = "Loading saved preview path…"
            Thread({
                val request = try {
                    val database = ANvrDatabase.get(applicationContext)
                    val camera = database.cameras().find(concurrentCameraId)
                    val preview = database.cameras().preview(concurrentCameraId)
                    val credentialRef = camera?.credentialRef
                    val recorder = database.recorder()
                    val policy = recorder.policy(concurrentCameraId)
                    val sessionId = recorder.latestSession(concurrentCameraId)?.id
                    if (camera == null || !camera.enabled || preview == null ||
                        preview.connectionUpdatedUtc != camera.updatedUtc ||
                        preview.path == camera.path ||
                        !CameraInputPolicy.previewPath(preview.path) ||
                        credentialRef == null ||
                        !CameraSecretEnvelope.isValidCameraId(credentialRef) ||
                        policy?.videoEnabled != true || sessionId == null ||
                        ContinuousRecordingService.activeCameraId.get() != concurrentCameraId)
                        null
                    else {
                        val secret = CameraCredentialStore(applicationContext)
                            .load(credentialRef)
                        if (secret == null) null else try {
                            Request(camera.host, camera.port, preview.path,
                                camera.username, secret.toString(Charsets.UTF_8), true,
                                concurrentCameraId, camera.updatedUtc,
                                recorder.readyCount(concurrentCameraId), sessionId)
                        } finally { secret.fill(0) }
                    }
                } catch (_: Exception) { null }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (request == null) status.text =
                        "Preview needs a saved separate path and active video recorder"
                    else startLive(request, true)
                }
            }, "a-nvr-concurrent-preview-load").start()
            return
        }
        val savedCameraId = pendingSavedCameraId.getAndSet(null)
        if (savedCameraId != null) {
            savedFirstFrameRendered.set(false)
            header.text = "A-NVR saved camera live view"
            close.text = "Close live view"
            status.text = "Loading saved camera…"
            Thread({
                val request = try {
                    val camera = ANvrDatabase.get(applicationContext).cameras()
                        .find(savedCameraId)
                    val credentialRef = camera?.credentialRef
                    if (camera == null || !camera.enabled || credentialRef == null ||
                        !CameraSecretEnvelope.isValidCameraId(credentialRef)) null
                    else {
                        val secret = CameraCredentialStore(applicationContext)
                            .load(credentialRef)
                        if (secret == null) null else try {
                            Request(camera.host, camera.port, camera.path,
                                camera.username, secret.toString(Charsets.UTF_8), false,
                                savedCameraId, camera.updatedUtc)
                        } finally { secret.fill(0) }
                    }
                } catch (_: Exception) { null }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (request == null) status.text = "Saved camera or device login unavailable"
                    else startLive(request, true)
                }
            }, "a-nvr-saved-live-load").start()
            return
        }
        val request = pending.getAndSet(null)
        if (request == null) {
            status.text = "Live test request unavailable"
            return
        }
        startLive(request, false)
    }

    private fun startLive(request: Request, savedMode: Boolean) {
        val view = playerView ?: return
        if (request.concurrentTest &&
            (if (request.baselineSessionId != null)
                ContinuousRecordingService.activeCameraId.get() != request.savedCameraId
            else PhaseZeroRecordingService.reconciledState() != "RUNNING_UNVERIFIED")) {
            status.text = "Capacity test requires an active bounded recording"
            return
        }
        val cm = getSystemService(ConnectivityManager::class.java)
        val network = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                cm.getLinkProperties(it)?.linkAddresses?.any { link ->
                    val local = link.address as? Inet4Address
                    val remote = InetAddress.getByName(request.host) as? Inet4Address
                    local != null && remote != null &&
                        PhaseZeroIpv4Subnet.matches(local.address, remote.address, link.prefixLength)
                } == true
        }
        if (network == null) {
            status.text = "No same-network Wi-Fi route for live view"
            return
        }

        try {
            val userInfo = if (request.username.isEmpty()) "" else
                "${android.net.Uri.encode(request.username)}:${android.net.Uri.encode(request.password)}@"
            val uri = "rtsp://$userInfo${request.host}:${request.port}${request.path}"
            val media = ExoPlayer.Builder(this).build()
            player = media
            view.player = media
            media.volume = 0f
            media.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    firstFrame = true
                    if (savedMode && request.baselineSessionId != null) {
                        concurrentPreviewFrameRendered.set(true)
                        verifyConcurrentPreview(request)
                    } else if (savedMode) {
                        savedFirstFrameRendered.set(true)
                        val format = media.videoFormat
                        val cameraId = request.savedCameraId
                        val connectionVersion = request.connectionUpdatedUtc
                        if (format != null && cameraId != null &&
                            connectionVersion != null && format.width > 0 &&
                            format.height > 0) {
                            val codec = when (format.sampleMimeType) {
                                MimeTypes.VIDEO_H264 -> "H264"
                                MimeTypes.VIDEO_H265 -> "HEVC"
                                else -> "OTHER"
                            }
                            val observation = CameraCapabilityEntity(cameraId,
                                System.currentTimeMillis(), connectionVersion, codec,
                                format.width, format.height,
                                format.bitrate.takeIf { it > 0 }, true)
                            Thread({
                                try {
                                    val database = ANvrDatabase.get(applicationContext)
                                    database.runInTransaction {
                                        if (database.cameras().find(cameraId)?.updatedUtc ==
                                            connectionVersion) database.cameras()
                                            .saveCapability(observation)
                                    }
                                } catch (_: Exception) { }
                            }, "a-nvr-capability-save").start()
                        }
                    }
                    status.text = if (request.baselineSessionId != null)
                        "Preview frame rendered; waiting for a saved video segment"
                    else if (request.concurrentTest)
                        "Live frame rendered during recording. Verify the recorder result after this test."
                    else if (savedMode) "Live frame rendered from saved camera"
                    else "Live frame rendered. Confirm this is the selected camera."
                }

                override fun onPlayerError(error: PlaybackException) {
                    status.text = "Live view failed. Camera login, stream format, or route may be unsupported."
                    releasePreview()
                }
            })
            val source = RtspMediaSource.Factory()
                .setSocketFactory(network.socketFactory)
                .setForceUseRtpTcp(true)
                .setTimeoutMs(10_000)
                .createMediaSource(MediaItem.fromUri(uri))
            status.text = "Connecting to live camera…"
            media.setMediaSource(source)
            media.prepare()
            media.playWhenReady = true
            handler.postDelayed({
                if (!firstFrame && player != null) {
                    status.text = "No live frame arrived within 20 seconds"
                    releasePreview()
                }
            }, 20_000)
            if (!savedMode) handler.postDelayed({
                if (player != null) {
                    status.text = "60-second live test ended"
                    releasePreview()
                }
            }, 60_000)
        } catch (_: Exception) {
            status.text = "Live view could not start"
            releasePreview()
        }
    }

    private fun releasePreview() {
        verificationCancelled.set(true)
        handler.removeCallbacksAndMessages(null)
        playerView?.player = null
        player?.release()
        player = null
    }

    private fun verifyConcurrentPreview(request: Request) {
        val cameraId = request.savedCameraId ?: return
        val sessionId = request.baselineSessionId ?: return
        val baseline = request.baselineReadyCount ?: return
        val version = request.connectionUpdatedUtc ?: return
        Thread({
            var verified = false
            for (attempt in 0 until 180) {
                if (verificationCancelled.get() ||
                    ContinuousRecordingService.activeCameraId.get() != cameraId) break
                try {
                    val database = ANvrDatabase.get(applicationContext)
                    val recorder = database.recorder()
                    if (recorder.readyCount(cameraId) > baseline &&
                        recorder.newestReadySegment(cameraId)?.sessionId == sessionId) {
                        database.runInTransaction {
                            val camera = database.cameras().find(cameraId)
                            if (camera?.updatedUtc == version &&
                                ContinuousRecordingService.activeCameraId.get() == cameraId) {
                                verified = database.cameras().markPreviewVerified(cameraId,
                                    request.path, version, System.currentTimeMillis()) == 1
                            }
                        }
                        break
                    }
                } catch (_: Exception) { break }
                try { Thread.sleep(1_000) }
                catch (_: InterruptedException) { break }
            }
            val outcome = verified && !verificationCancelled.get()
            if (outcome) concurrentPreviewVerified.set(true)
            runOnUiThread {
                if (!isFinishing && !isDestroyed) status.text = if (outcome)
                    "Concurrent preview verified with a new saved segment"
                else "Preview not verified; Home will protect recording"
            }
        }, "a-nvr-concurrent-preview-verify").start()
    }

    override fun onStop() {
        releasePreview()
        finish()
        super.onStop()
    }

    override fun onDestroy() {
        releasePreview()
        playerView = null
        super.onDestroy()
    }
}
