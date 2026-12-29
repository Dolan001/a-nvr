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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicReference

/** Visible-only Phase 0 live RTSP probe. It never controls the recording service. */
class PhaseZeroLiveActivity : Activity() {
    data class Request(val host: String, val port: Int, val path: String,
                       val username: String, val password: String,
                       val concurrentTest: Boolean)

    companion object {
        val pending = AtomicReference<Request?>(null)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var firstFrame = false
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (16 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }
        layout.addView(TextView(this).apply {
            text = "A-NVR 60-second live view test"
        })
        status = TextView(this).apply { text = "Checking local Wi-Fi route…" }
        layout.addView(status)
        val view = PlayerView(this).apply { useController = false }
        playerView = view
        layout.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (300 * resources.displayMetrics.density).toInt()))
        layout.addView(Button(this).apply {
            text = "Close live test"
            setOnClickListener { finish() }
        })
        setContentView(layout)

        val request = pending.getAndSet(null)
        if (request == null) {
            status.text = "Live test request unavailable"
            return
        }
        if (request.concurrentTest &&
            PhaseZeroRecordingService.reconciledState() != "RUNNING_UNVERIFIED") {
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
            status.text = "No same-network Wi-Fi route for live test"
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
                    status.text = if (request.concurrentTest)
                        "Live frame rendered during recording. Verify the recorder result after this test."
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
            handler.postDelayed({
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
        handler.removeCallbacksAndMessages(null)
        playerView?.player = null
        player?.release()
        player = null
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
