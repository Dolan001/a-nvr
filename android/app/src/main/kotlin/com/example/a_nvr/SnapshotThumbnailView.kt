package com.example.a_nvr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Lazy camera-owned thumbnails. Decoding stays native and the queue is capped. */
internal class SnapshotThumbnailFactory : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
    override fun create(context: Context, viewId: Int, args: Any?): PlatformView {
        val request = args as? Map<*, *>
        return SnapshotThumbnailView(context,
            request?.get("cameraId") as? String ?: "",
            request?.get("imageId") as? String ?: "")
    }
}

internal class SnapshotThumbnailView(private val context: Context,
    private val cameraId: String, private val imageId: String) : PlatformView {
    companion object {
        @Volatile var lastRenderedImageId: String? = null
        private val executor = ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(16), ThreadPoolExecutor.AbortPolicy())
    }

    private val main = Handler(Looper.getMainLooper())
    private val container = FrameLayout(context)
    private val image = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val status = TextView(context).apply {
        text = "Loading image…"
        setTextColor(0xffffffff.toInt())
        setBackgroundColor(0x99000000.toInt())
    }
    @Volatile private var disposed = false
    private var bitmap: Bitmap? = null

    init {
        container.addView(image, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        container.addView(status, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
            !CameraSecretEnvelope.isValidCameraId(imageId)) {
            status.text = "Image unavailable"
        } else try {
            executor.execute { load() }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            status.text = "Thumbnail busy"
        }
    }

    override fun getView(): View = container

    override fun dispose() {
        disposed = true
        image.setImageDrawable(null)
        bitmap?.recycle()
        bitmap = null
    }

    private fun load() {
        var leased = false
        val decoded = try {
            val file = synchronized(MediaLeaseRegistry.LOCK) {
                val row = ANvrDatabase.get(context.applicationContext).snapshots()
                    .find(cameraId, imageId)
                val owned = row?.takeIf { it.state in setOf("READY", "RECOVERED") }
                    ?.let { SnapshotRecovery.owned(cameraId,
                        context.applicationContext.filesDir, it.relativePath, false) }
                if (owned?.isFile == true) {
                    MediaLeaseRegistry.acquire(imageId)
                    leased = true
                    owned
                } else null
            }
            if (file == null) null else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
                    var sample = 1
                    while (bounds.outWidth / sample > 256 ||
                        bounds.outHeight / sample > 256) sample *= 2
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                }
            }
        } catch (_: OutOfMemoryError) { null }
          catch (_: Exception) { null }
          finally {
              if (leased) synchronized(MediaLeaseRegistry.LOCK) {
                  MediaLeaseRegistry.release(imageId)
              }
          }
        main.post {
            if (disposed) decoded?.recycle()
            else if (decoded == null) status.text = "Image unavailable"
            else {
                bitmap = decoded
                image.setImageBitmap(decoded)
                status.visibility = View.GONE
                lastRenderedImageId = imageId
            }
        }
    }
}
