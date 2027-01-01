package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory
import java.net.Inet4Address
import java.net.InetAddress

/** At most two foreground grid decoders. The recorder always gets priority. */
internal object HomeLiveTileRegistry {
    private val main = Handler(Looper.getMainLooper())
    private val tiles = LinkedHashSet<HomeLiveTile>()
    private var resumed = false

    fun add(tile: HomeLiveTile): Boolean {
        if (tiles.size >= 2) return false
        tiles.add(tile)
        main.post { if (resumed && tiles.contains(tile)) tile.resume() }
        return true
    }

    fun remove(tile: HomeLiveTile) { tiles.remove(tile) }

    fun pauseAll() {
        resumed = false
        tiles.toList().forEach { it.pause() }
    }

    fun resumeAll() {
        resumed = true
        tiles.toList().forEach { it.resume() }
    }

    fun recorderStarting() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            tiles.toList().forEach { it.pauseForRecorder() }
        } else main.post { tiles.toList().forEach { it.pauseForRecorder() } }
    }

    fun pauseCamera(cameraId: String) = main.post {
        tiles.toList().forEach { if (it.belongsTo(cameraId)) it.pause() }
    }

    fun recorderFinished() = main.post {
        if (resumed) tiles.toList().forEach { it.resume() }
    }

    fun activePlayers(): Int = tiles.count { it.hasPlayer() }

    fun renderedPlayersFor(cameraId: String): Int =
        tiles.count { it.hasRenderedFrame(cameraId) }
}

internal class HomeLiveTileFactory : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
    override fun create(context: Context, viewId: Int, args: Any?): PlatformView {
        val cameraId = (args as? Map<*, *>)?.get("cameraId") as? String ?: ""
        return HomeLiveTile(context, cameraId)
    }
}

internal class HomeLiveTile(private val context: Context,
    private val cameraId: String) : PlatformView {
    companion object {
        @Volatile var firstFrameCameraId: String? = null
    }

    private val main = Handler(Looper.getMainLooper())
    private val container = FrameLayout(context)
    private val playerView = PlayerView(context).apply { useController = false }
    private val status = TextView(context).apply {
        text = "Loading live camera…"
        setBackgroundColor(0x99000000.toInt())
        setTextColor(0xffffffff.toInt())
    }
    private var player: ExoPlayer? = null
    private var firstFrame = false
    @Volatile private var disposed = false
    @Volatile private var generation = 0
    private var admitted = false

    init {
        container.addView(playerView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        container.addView(status, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
            status.text = "Invalid camera"
        } else {
            admitted = HomeLiveTileRegistry.add(this)
            if (!admitted) status.text = "Preview capacity reached"
        }
    }

    override fun getView(): View = container

    fun hasPlayer(): Boolean = player != null

    fun belongsTo(expectedCameraId: String): Boolean = cameraId == expectedCameraId

    fun hasRenderedFrame(expectedCameraId: String): Boolean =
        cameraId == expectedCameraId && player != null && firstFrame

    override fun dispose() {
        disposed = true
        generation++
        if (admitted) HomeLiveTileRegistry.remove(this)
        releasePlayer()
    }

    fun pause() {
        generation++
        releasePlayer()
        if (!disposed) status.text = "Preview paused"
    }

    fun pauseForRecorder() {
        pause()
        if (!disposed) status.text = "Preview paused for recording"
    }

    fun resume() {
        if (disposed || !admitted || player != null) return
        val activeCameraId = ContinuousRecordingService.activeCameraId.get()
        if ((activeCameraId != null && activeCameraId != cameraId) ||
            PhaseZeroStatePolicy.isTransient(PhaseZeroRecordingService.reconciledState())) {
            status.text = "Preview paused for recording"
            return
        }
        val token = ++generation
        firstFrame = false
        status.text = "Connecting to live camera…"
        Thread({
            val uri = try {
                val database = ANvrDatabase.get(context.applicationContext)
                val camera = database.cameras().find(cameraId)
                val preview = database.cameras().preview(cameraId)
                val ref = camera?.credentialRef
                if (camera == null || !camera.enabled || ref == null ||
                    !CameraSecretEnvelope.isValidCameraId(ref)) null
                else {
                    val recordingThisCamera =
                        ContinuousRecordingService.activeCameraId.get() == cameraId
                    val selectedPath = if (!recordingThisCamera) camera.path
                        else if (preview?.state == "VERIFIED_CONCURRENT" &&
                            preview.connectionUpdatedUtc == camera.updatedUtc &&
                            preview.path != camera.path &&
                            CameraInputPolicy.previewPath(preview.path)) preview.path else null
                    if (selectedPath == null) null else {
                    val secret = CameraCredentialStore(context).load(ref)
                    if (secret == null) null else try {
                        if (!CameraInputPolicy.savedCamera(camera.name, camera.host,
                                camera.port, selectedPath, camera.username,
                                secret.toString(Charsets.UTF_8))) null
                        else {
                            val username = android.net.Uri.encode(camera.username)
                            val password = android.net.Uri.encode(secret.toString(Charsets.UTF_8))
                            "rtsp://$username:$password@${camera.host}:${camera.port}$selectedPath"
                        }
                    } finally { secret.fill(0) }
                    }
                }
            } catch (_: Exception) { null }
            main.post {
                if (disposed || token != generation) return@post
                if (uri == null) status.text = if (
                    ContinuousRecordingService.activeCameraId.get() == cameraId)
                    "Preview paused for recording" else "Camera setup unavailable"
                else startPlayer(uri, token)
            }
        }, "a-nvr-grid-camera-load").start()
    }

    private fun startPlayer(uri: String, token: Int) {
        val host = try { android.net.Uri.parse(uri).host } catch (_: Exception) { null }
        if (host == null) { status.text = "Camera route unavailable"; return }
        val remote = try { InetAddress.getByName(host) as? Inet4Address }
            catch (_: Exception) { null }
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.allNetworks.firstOrNull { candidate ->
            manager.getNetworkCapabilities(candidate)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                manager.getLinkProperties(candidate)?.linkAddresses?.any { link ->
                    val local = link.address as? Inet4Address
                    local != null && remote != null && PhaseZeroIpv4Subnet.matches(
                        local.address, remote.address, link.prefixLength)
                } == true
        }
        if (network == null) { status.text = "Camera route unavailable"; return }
        try {
            val media = ExoPlayer.Builder(context).build()
            player = media
            playerView.player = media
            media.volume = 0f
            media.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    if (token == generation && !disposed) {
                        firstFrameCameraId = cameraId
                        firstFrame = true
                        status.text = "Live"
                    }
                }
                override fun onPlayerError(error: PlaybackException) {
                    if (token == generation && !disposed) {
                        releasePlayer()
                        status.text = "Live view unavailable"
                    }
                }
            })
            media.setMediaSource(RtspMediaSource.Factory()
                .setSocketFactory(network.socketFactory)
                .setForceUseRtpTcp(true)
                .setTimeoutMs(10_000)
                .createMediaSource(MediaItem.fromUri(uri)))
            media.prepare()
            media.playWhenReady = true
            main.postDelayed({
                if (token == generation && !disposed && !firstFrame) {
                    releasePlayer()
                    status.text = "No live frame arrived"
                }
            }, 20_000)
        } catch (_: Exception) {
            releasePlayer()
            status.text = "Live view unavailable"
        }
    }

    private fun releasePlayer() {
        playerView.player = null
        player?.release()
        player = null
    }
}
