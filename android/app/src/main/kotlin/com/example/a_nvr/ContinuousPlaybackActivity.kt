package com.example.a_nvr

import android.app.Activity
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.io.File
import java.io.FileInputStream

/** Explicit playback of one READY segment with camera and media ownership checks. */
class ContinuousPlaybackActivity : Activity() {
    companion object {
        const val CAMERA_ID = "cameraId"
        const val SEGMENT_ID = "segmentId"
    }

    private var player: MediaPlayer? = null
    private var input: FileInputStream? = null
    private var leasedSegmentId: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private var progressTask: Runnable? = null
    private lateinit var status: TextView
    private lateinit var surface: SurfaceView
    private lateinit var position: TextView
    private lateinit var seek: SeekBar
    private lateinit var pauseResume: Button
    private var prepared = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (16 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }
        layout.addView(TextView(this).apply { text = "A-NVR saved recording playback" })
        status = TextView(this).apply { text = "Checking segment ownership…" }
        layout.addView(status)
        surface = SurfaceView(this)
        layout.addView(surface, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (260 * resources.displayMetrics.density).toInt()))
        position = TextView(this).apply { text = "Position unavailable" }
        layout.addView(position)
        seek = SeekBar(this).apply { isEnabled = false }
        layout.addView(seek)
        pauseResume = Button(this).apply {
            text = "Pause"
            isEnabled = false
            setOnClickListener {
                val media = player ?: return@setOnClickListener
                if (!prepared) return@setOnClickListener
                try {
                    if (media.isPlaying) {
                        media.pause()
                        stopProgress()
                        text = "Resume"
                        status.text = "Playback paused"
                    } else {
                        media.start()
                        text = "Pause"
                        status.text = "Playback resumed"
                        startProgress()
                    }
                } catch (_: Exception) { status.text = "Playback control failed" }
            }
        }
        layout.addView(pauseResume)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) { }
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser && prepared) position.text = "Position ${value / 1000} s"
            }
            override fun onStopTrackingTouch(bar: SeekBar) {
                val media = player ?: return
                if (!prepared) return
                try {
                    status.text = "Seeking…"
                    media.seekTo(bar.progress)
                }
                catch (_: Exception) { status.text = "Seek failed" }
            }
        })
        layout.addView(Button(this).apply { text = "Close"; setOnClickListener { finish() } })
        setContentView(layout)
        val cameraId = intent.getStringExtra(CAMERA_ID) ?: ""
        val segmentId = intent.getStringExtra(SEGMENT_ID) ?: ""
        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
            !CameraSecretEnvelope.isValidCameraId(segmentId)) {
            status.text = "Recording unavailable"
            return
        }
        Thread({
            val clip = try {
                synchronized(MediaLeaseRegistry.LOCK) {
                    val segment = ANvrDatabase.get(applicationContext).recorder()
                        .segment(cameraId, segmentId)
                    if (segment == null || segment.state !in setOf("READY", "RECOVERED")) null
                    else ownedClip(cameraId, segment.relativePath)?.also {
                        MediaLeaseRegistry.acquire(segmentId)
                        leasedSegmentId = segmentId
                    }
                }
            } catch (_: Exception) { null }
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    releaseLease()
                    return@runOnUiThread
                }
                if (clip == null) status.text = "Recording unavailable"
                else startPlayback(clip)
            }
        }, "a-nvr-recording-playback-lookup").start()
    }

    private fun ownedClip(cameraId: String, relativePath: String): File? {
        if (!OwnedMediaPathPolicy.videoPath(cameraId, relativePath, false)) return null
        val root = File(filesDir, "media/v1/$cameraId/video").canonicalFile
        val clip = File(filesDir, relativePath).canonicalFile
        return if (clip.path.startsWith(root.path + File.separator) && clip.isFile) clip else null
    }

    private fun startPlayback(clip: File) {
        try {
            input = FileInputStream(clip)
            val media = MediaPlayer()
            player = media
            media.setDataSource(input!!.fd)
            media.setOnPreparedListener {
                prepared = true
                seek.max = it.duration.coerceAtLeast(0)
                seek.isEnabled = seek.max > 0
                pauseResume.isEnabled = true
                status.text = "Playback started"
                it.start()
                startProgress()
            }
            media.setOnCompletionListener {
                status.text = "Playback completed"
                pauseResume.text = "Resume"
                stopProgress()
            }
            media.setOnSeekCompleteListener {
                status.text = "Seek completed"
            }
            media.setOnErrorListener { _, _, _ ->
                stopProgress()
                seek.isEnabled = false
                pauseResume.isEnabled = false
                status.text = "Playback failed"
                true
            }
            var prepareRequested = false
            fun prepare(holder: SurfaceHolder) {
                if (prepareRequested) return
                try {
                    media.setDisplay(holder)
                    prepareRequested = true
                    media.prepareAsync()
                } catch (_: Exception) { status.text = "Playback failed" }
            }
            surface.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) = prepare(holder)
                override fun surfaceChanged(holder: SurfaceHolder, format: Int,
                    width: Int, height: Int) { }
                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    try { if (media.isPlaying) media.pause() } catch (_: Exception) { }
                    try { media.setDisplay(null) } catch (_: Exception) { }
                }
            })
            if (surface.holder.surface.isValid) prepare(surface.holder)
        } catch (_: Exception) {
            status.text = "Playback failed"
            player?.release()
            player = null
            input?.close()
            input = null
            releaseLease()
        }
    }

    private fun startProgress() {
        stopProgress()
        val task = object : Runnable {
            override fun run() {
                val media = player ?: return
                if (!prepared || isFinishing || isDestroyed) return
                try {
                    val ms = media.currentPosition.coerceIn(0, seek.max)
                    seek.progress = ms
                    position.text = "Position ${ms / 1000} / ${seek.max / 1000} s"
                } catch (_: Exception) { return }
                handler.postDelayed(this, 1000)
            }
        }
        progressTask = task
        handler.post(task)
    }

    private fun stopProgress() {
        progressTask?.let(handler::removeCallbacks)
        progressTask = null
    }

    override fun onPause() {
        stopProgress()
        try { if (player?.isPlaying == true) player?.pause() } catch (_: Exception) { }
        if (prepared) pauseResume.text = "Resume"
        super.onPause()
    }

    override fun onDestroy() {
        stopProgress()
        player?.release()
        player = null
        input?.close()
        input = null
        releaseLease()
        super.onDestroy()
    }

    private fun releaseLease() {
        synchronized(MediaLeaseRegistry.LOCK) {
            leasedSegmentId?.let { MediaLeaseRegistry.release(it) }
            leasedSegmentId = null
        }
    }
}
