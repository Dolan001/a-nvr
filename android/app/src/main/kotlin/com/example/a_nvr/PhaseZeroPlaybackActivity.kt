package com.example.a_nvr

import android.app.Activity
import android.media.MediaPlayer
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.FileInputStream

/** Private, explicit Phase 0 playback check. It has no recorder control. */
class PhaseZeroPlaybackActivity : Activity() {
    private var player: MediaPlayer? = null
    private var input: FileInputStream? = null
    private var prepared = false
    private var prepareRequested = false
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (16 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }
        layout.addView(TextView(this).apply { text = "A-NVR private playback check" })
        status = TextView(this).apply { text = "Preparing private clip…" }
        layout.addView(status)
        val surface = SurfaceView(this)
        layout.addView(surface, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (260 * resources.displayMetrics.density).toInt()))
        layout.addView(Button(this).apply {
            text = "Replay"
            setOnClickListener {
                if (prepared) {
                    player?.seekTo(0)
                    player?.start()
                    status.text = "Playback started"
                }
            }
        })
        layout.addView(Button(this).apply {
            text = "Close"
            setOnClickListener { finish() }
        })
        setContentView(layout)

        val clip = PhaseZeroClipFiles.playable(this, PhaseZeroRecordingService.reconciledState())
        if (clip == null) {
            status.text = "No metadata-verified private test clip found"
            return
        }
        try {
            input = FileInputStream(clip)
            val media = MediaPlayer()
            player = media
            media.setDataSource(input!!.fd)
            media.setOnPreparedListener {
                prepared = true
                status.text = "Playback started"
                it.start()
            }
            media.setOnCompletionListener { status.text = "Playback completed" }
            media.setOnErrorListener { _, _, _ ->
                status.text = "Playback failed"
                true
            }
            surface.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    try {
                        media.setDisplay(holder)
                        if (!prepareRequested) {
                            prepareRequested = true
                            media.prepareAsync()
                        }
                    } catch (_: Exception) {
                        status.text = "Playback failed"
                    }
                }
                override fun surfaceChanged(holder: SurfaceHolder, format: Int,
                                            width: Int, height: Int) { }
                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    pausePlayback()
                    try { media.setDisplay(null) } catch (_: IllegalStateException) { }
                }
            })
        } catch (_: Exception) {
            status.text = "Playback failed"
            player?.release()
            player = null
            input?.close()
            input = null
        }
    }

    override fun onPause() {
        pausePlayback()
        super.onPause()
    }

    private fun pausePlayback() {
        try {
            if (player?.isPlaying == true) player?.pause()
        } catch (_: IllegalStateException) { }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        input?.close()
        input = null
        super.onDestroy()
    }
}
