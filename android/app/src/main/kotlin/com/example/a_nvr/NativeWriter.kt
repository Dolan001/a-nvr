package com.example.a_nvr

/** Phase 0 writer; only a native service may own its handle and worker thread. */
internal object NativeWriter {
    init {
        System.loadLibrary("avutil")
        System.loadLibrary("avcodec")
        System.loadLibrary("avformat")
        System.loadLibrary("a_nvr_writer")
    }

    external fun create(): Long
    external fun run(handle: Long, url: String, localAddress: String, partPath: String, seconds: Int): Int
    /** First/last packet receipt UTC ms, source timestamp span us, packet count. */
    external fun stats(handle: Long): LongArray?
    external fun cancel(handle: Long)
    external fun destroy(handle: Long)
}
