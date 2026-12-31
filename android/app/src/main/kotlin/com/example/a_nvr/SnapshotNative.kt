package com.example.a_nvr

/** One-shot native H.264 frame decode and bounded JPEG encode. */
internal object SnapshotNative {
    init {
        System.loadLibrary("avutil")
        System.loadLibrary("swscale")
        System.loadLibrary("avcodec")
        System.loadLibrary("avformat")
        System.loadLibrary("a_nvr_writer")
    }

    external fun create(): Long
    external fun capture(handle: Long, url: String, localAddress: String,
        partPath: String): LongArray?
    external fun cancel(handle: Long)
    external fun destroy(handle: Long)
}
