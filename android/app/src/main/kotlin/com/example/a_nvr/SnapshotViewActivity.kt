package com.example.a_nvr

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.atomic.AtomicBoolean

/** One private, camera-owned READY JPEG; no media path crosses Flutter. */
internal class SnapshotViewActivity : Activity() {
    companion object {
        const val CAMERA_ID = "cameraId"
        const val IMAGE_ID = "imageId"
        val verifiedImageRendered = AtomicBoolean(false)
    }

    private var bitmap: Bitmap? = null
    private var leasedId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE)
        verifiedImageRendered.set(false)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val status = TextView(this).apply { text = "Loading private image…" }
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        layout.addView(status)
        layout.addView(image, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        layout.addView(Button(this).apply { text = "Close image"; setOnClickListener { finish() } })
        setContentView(layout)
        val cameraId = intent.getStringExtra(CAMERA_ID) ?: ""
        val imageId = intent.getStringExtra(IMAGE_ID) ?: ""
        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
            !CameraSecretEnvelope.isValidCameraId(imageId)) {
            status.text = "Image unavailable"
            return
        }
        Thread({
            val loaded = try {
                synchronized(MediaLeaseRegistry.LOCK) {
                    val dao = ANvrDatabase.get(applicationContext).snapshots()
                    if (!SnapshotRecovery.repairReadyPaths(cameraId, filesDir, dao))
                        throw IllegalStateException("Image path reconciliation failed")
                    val row = dao.find(cameraId, imageId)
                    val file = row?.takeIf { it.state in setOf("READY", "RECOVERED") }
                        ?.let { SnapshotRecovery.owned(cameraId, filesDir,
                            it.relativePath, false) }
                    if (file == null || !file.isFile) null else {
                        MediaLeaseRegistry.acquire(imageId)
                        leasedId = imageId
                        BitmapFactory.decodeFile(file.absolutePath)
                    }
                }
            } catch (_: Exception) { null }
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    loaded?.recycle()
                    releaseLease()
                } else if (loaded == null) {
                    status.text = "Image unavailable"
                    releaseLease()
                } else {
                    bitmap = loaded
                    image.setImageBitmap(loaded)
                    status.text = "Private camera image"
                    verifiedImageRendered.set(true)
                }
            }
        }, "a-nvr-image-view").start()
    }

    override fun onDestroy() {
        bitmap?.recycle()
        bitmap = null
        releaseLease()
        super.onDestroy()
    }

    private fun releaseLease() {
        synchronized(MediaLeaseRegistry.LOCK) {
            leasedId?.let { MediaLeaseRegistry.release(it) }
            leasedId = null
        }
    }
}
