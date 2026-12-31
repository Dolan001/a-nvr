package com.example.a_nvr

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

/** User-chosen local document export of one camera-owned verified JPEG. */
internal class SnapshotExportActivity : Activity() {
    companion object {
        const val CAMERA_ID = "cameraId"
        const val IMAGE_ID = "imageId"
        private const val CREATE_DOCUMENT = 232
        val verifiedPickerRequested = AtomicBoolean(false)
    }

    private data class Source(val file: File, val bytes: Long, val capturedUtc: Long)
    private var source: Source? = null
    private var leasedId: String? = null
    private val cancelled = AtomicBoolean(false)
    @Volatile private var exporting = false
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        verifiedPickerRequested.set(false)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (16 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }
        status = TextView(this).apply { text = "Checking image ownership…" }
        layout.addView(status)
        layout.addView(Button(this).apply {
            text = "Close"
            setOnClickListener { finish() }
        })
        setContentView(layout)
        val cameraId = intent.getStringExtra(CAMERA_ID) ?: ""
        val imageId = intent.getStringExtra(IMAGE_ID) ?: ""
        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
            !CameraSecretEnvelope.isValidCameraId(imageId)) {
            status.text = "Image unavailable"
            return
        }
        Thread({
            val selected = try {
                synchronized(MediaLeaseRegistry.LOCK) {
                    val dao = ANvrDatabase.get(applicationContext).snapshots()
                    if (!SnapshotRecovery.repairReadyPaths(cameraId, filesDir, dao))
                        throw IllegalStateException("Image path reconciliation failed")
                    val row = dao.find(cameraId, imageId)
                    val file = row?.takeIf { it.state in setOf("READY", "RECOVERED") }
                        ?.let { SnapshotRecovery.owned(cameraId, filesDir,
                            it.relativePath, false) }
                    if (row == null || file == null || !SnapshotRecovery.valid(file,
                            row.width, row.height, row.byteSize)) null
                    else {
                        MediaLeaseRegistry.acquire(imageId)
                        leasedId = imageId
                        Source(file, row.byteSize, row.capturedUtc)
                    }
                }
            } catch (_: Exception) { null }
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    releaseLease()
                    return@runOnUiThread
                }
                if (selected == null) status.text = "Image unavailable"
                else {
                    source = selected
                    openPicker(selected.capturedUtc)
                }
            }
        }, "a-nvr-image-export-lookup").start()
    }

    private fun openPicker(capturedUtc: Long) {
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(capturedUtc))
        val request = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/jpeg"
            putExtra(Intent.EXTRA_TITLE, "A-NVR_$stamp.jpg")
        }
        try {
            status.text = "Choose where to save this image"
            startActivityForResult(request, CREATE_DOCUMENT)
            verifiedPickerRequested.set(true)
        } catch (_: Exception) {
            status.text = "No document picker is available"
            releaseLease()
        }
    }

    @Deprecated("Android activity result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != CREATE_DOCUMENT) return
        val selected = source
        val destination = data?.data
        if (resultCode != RESULT_OK || selected == null || destination == null) {
            releaseLease()
            finish()
            return
        }
        exporting = true
        status.text = "Exporting selected image…"
        Thread({
            val copied = try {
                contentResolver.openOutputStream(destination, "w")?.use { output ->
                    RecordingExportCopier.copy(selected.file, output, selected.bytes,
                        cancelled::get)
                } == true
            } catch (_: Exception) { false }
            releaseLease()
            exporting = false
            runOnUiThread {
                if (!isDestroyed) status.text = if (copied) "Export completed"
                    else "Export failed; the destination may contain a partial image"
            }
        }, "a-nvr-image-export-copy").start()
    }

    override fun onDestroy() {
        cancelled.set(true)
        if (!exporting) releaseLease()
        super.onDestroy()
    }

    private fun releaseLease() {
        synchronized(MediaLeaseRegistry.LOCK) {
            leasedId?.let { MediaLeaseRegistry.release(it) }
            leasedId = null
        }
    }
}
