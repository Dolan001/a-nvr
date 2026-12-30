package com.example.a_nvr

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

/** System-picker export of one verified camera-owned recording. */
class ContinuousExportActivity : Activity() {
    companion object {
        const val CAMERA_ID = "cameraId"
        const val SEGMENT_ID = "segmentId"
        private const val CREATE_DOCUMENT = 231
    }

    private data class Source(val file: File, val bytes: Long, val startUtc: Long)
    private var source: Source? = null
    private var leasedSegmentId: String? = null
    private val cancelled = AtomicBoolean(false)
    @Volatile private var exporting = false
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (16 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }
        status = TextView(this).apply { text = "Checking recording ownership…" }
        layout.addView(status)
        layout.addView(Button(this).apply {
            text = "Close"
            setOnClickListener { finish() }
        })
        setContentView(layout)
        val cameraId = intent.getStringExtra(CAMERA_ID) ?: ""
        val segmentId = intent.getStringExtra(SEGMENT_ID) ?: ""
        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
            !CameraSecretEnvelope.isValidCameraId(segmentId)) {
            status.text = "Recording unavailable"
            return
        }
        Thread({
            val selected = try {
                synchronized(MediaLeaseRegistry.LOCK) {
                    val row = ANvrDatabase.get(applicationContext).recorder()
                        .segment(cameraId, segmentId)
                    if (row == null || row.state !in setOf("READY", "RECOVERED")) null
                    else ownedClip(cameraId, row.relativePath)?.let { file ->
                        if (file.length() != row.byteSize) null
                        else {
                            MediaLeaseRegistry.acquire(segmentId)
                            leasedSegmentId = segmentId
                            Source(file, row.byteSize, row.startUtc)
                        }
                    }
                }
            } catch (_: Exception) { null }
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    releaseLease()
                    return@runOnUiThread
                }
                if (selected == null) status.text = "Recording unavailable"
                else {
                    source = selected
                    openPicker(selected.startUtc)
                }
            }
        }, "a-nvr-export-lookup").start()
    }

    private fun ownedClip(cameraId: String, relativePath: String): File? {
        if (!OwnedMediaPathPolicy.videoPath(cameraId, relativePath, false)) return null
        val raw = File(filesDir, relativePath)
        if (Files.isSymbolicLink(raw.toPath())) return null
        val root = File(filesDir, "media/v1/$cameraId/video").canonicalFile
        val file = raw.canonicalFile
        return if (file.path.startsWith(root.path + File.separator) && file.isFile)
            file else null
    }

    private fun openPicker(startUtc: Long) {
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(startUtc))
        val request = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/x-matroska"
            putExtra(Intent.EXTRA_TITLE, "A-NVR_$stamp.mkv")
        }
        try {
            status.text = "Choose where to save this recording"
            startActivityForResult(request, CREATE_DOCUMENT)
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
        status.text = "Exporting selected recording…"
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
                    else "Export failed; the destination may contain a partial file"
            }
        }, "a-nvr-export-copy").start()
    }

    override fun onDestroy() {
        cancelled.set(true)
        if (!exporting) releaseLease()
        super.onDestroy()
    }

    private fun releaseLease() {
        synchronized(MediaLeaseRegistry.LOCK) {
            leasedSegmentId?.let { MediaLeaseRegistry.release(it) }
            leasedSegmentId = null
        }
    }
}
