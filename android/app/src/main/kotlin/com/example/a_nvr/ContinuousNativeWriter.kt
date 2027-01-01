package com.example.a_nvr

/** Service-owned RTSP session; each segment reuses one native demuxer connection. */
internal object ContinuousNativeWriter {
    init {
        System.loadLibrary("avutil")
        System.loadLibrary("swscale")
        System.loadLibrary("avcodec")
        System.loadLibrary("avformat")
        System.loadLibrary("a_nvr_writer")
    }

    external fun create(): Long
    external fun open(handle: Long, url: String, localAddress: String): Int
    /** 0=keyframe rotation, 1=Stop, 2=keyframe deadline, 3=source disconnect. */
    external fun writeSegment(handle: Long, partPath: String, seconds: Int,
        reserveBytes: Long): Int
    /** Image-only stream monitor: no MKV file is opened or written. */
    external fun monitorImages(handle: Long, seconds: Int): Int
    /** Receipt first/last UTC ms, source PTS span us, packets, source DTS first/last us. */
    external fun stats(handle: Long): LongArray?
    /** Last received video packet and successful mux acceptance UTC ms; zero means unknown. */
    external fun progress(handle: Long): LongArray?
    /** Returns 0 when one bounded still-image request joins this RTSP session. */
    external fun requestSnapshot(handle: Long, partPath: String): Int
    /** 0=pending, 1=JPEG written, negative=failure; width/height/receipt UTC/bytes. */
    external fun snapshotResult(handle: Long): LongArray?
    external fun cancel(handle: Long)
    external fun destroy(handle: Long)
}
