#include <jni.h>
#include <atomic>
#include <cstdint>
#include <fcntl.h>
#include <sys/statvfs.h>
#include <unistd.h>
#include "phase0_completion.h"

extern "C" {
#include <libavcodec/codec_id.h>
#include <libavformat/avformat.h>
#include <libavutil/avutil.h>
#include <libavutil/mathematics.h>
#include <libavutil/time.h>
}

// Phase 0 only: one bounded H.264 RTSP/TCP to MKV stream-copy operation.
// The owning service must serialize run/cancel/destroy and retain every .part file
// for reconciliation. This function never marks footage healthy.
struct WriterHandle {
    std::atomic<bool> cancelled{false};
    std::atomic<bool> running{false};
    std::atomic<int64_t> deadline_us{0};
    std::atomic<int64_t> end_us{0};
    // Sanitized packet timing only; read by the owning service after run returns.
    int64_t first_receive_utc_ms = 0;
    int64_t last_receive_utc_ms = 0;
    int64_t source_span_us = 0;
    int64_t packet_count = 0;
};

static int interrupted(void *opaque) {
    auto *handle = static_cast<WriterHandle *>(opaque);
    const int64_t now = av_gettime_relative();
    return handle->cancelled.load() || now > handle->deadline_us.load() ||
           now > handle->end_us.load();
}

static int record(WriterHandle *handle, const char *url, const char *local_addr,
                  const char *path, int max_seconds) {
    if (!url || !local_addr || !path || !local_addr[0] ||
        (max_seconds != 30 && max_seconds != 300 && max_seconds != 1800 &&
         max_seconds != 3600) ||
        access(path, F_OK) == 0)
        return -1;
    handle->first_receive_utc_ms = 0;
    handle->last_receive_utc_ms = 0;
    handle->source_span_us = 0;
    handle->packet_count = 0;
    AVFormatContext *input = avformat_alloc_context();
    AVFormatContext *output = nullptr;
    AVPacket *packet = nullptr;
    AVDictionary *opts = nullptr;
    int result = -2;
    int video_index = -1;
    int packets_written = 0;
    int64_t first_packet_us = 0;
    int64_t first_pts_us = 0;
    int64_t last_pts_us = 0;
    bool have_pts = false;
    bool write_failed = false;
    bool trailer_ok = false;
    int limit_result = 0;
    int64_t last_space_check_us = 0;
    int64_t last_space_check_bytes = 0;

    if (!input) return -2;
    handle->end_us = av_gettime_relative() + int64_t(max_seconds + 15) * 1000000;
    input->interrupt_callback = {interrupted, handle};
    av_log_set_level(AV_LOG_QUIET); // Never emit camera URLs or native parser logs.
    av_dict_set(&opts, "rtsp_transport", "tcp", 0);
    av_dict_set(&opts, "localaddr", local_addr, 0);
    av_dict_set(&opts, "allowed_media_types", "video", 0);
    av_dict_set(&opts, "timeout", "10000000", 0);
    handle->deadline_us = av_gettime_relative() + 10000000;
    if (avformat_open_input(&input, url, nullptr, &opts) < 0) {
        result = -6; // No URL, address, credential or parser detail crosses JNI.
        goto done;
    }
    handle->deadline_us = av_gettime_relative() + 10000000;
    if (avformat_find_stream_info(input, nullptr) < 0) {
        result = -7;
        goto done;
    }
    video_index = av_find_best_stream(input, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (video_index < 0 || input->streams[video_index]->codecpar->codec_id != AV_CODEC_ID_H264) {
        result = -3;
        goto done;
    }
    if (avformat_alloc_output_context2(&output, nullptr, "matroska", path) < 0 || !output) goto done;
    {
        AVStream *out_stream = avformat_new_stream(output, nullptr);
        if (!out_stream || avcodec_parameters_copy(out_stream->codecpar,
                input->streams[video_index]->codecpar) < 0) goto done;
        out_stream->codecpar->codec_tag = 0;
        out_stream->time_base = input->streams[video_index]->time_base;
    }
    if (avio_open(&output->pb, path, AVIO_FLAG_WRITE) < 0) goto done;
    if (avformat_write_header(output, nullptr) < 0) goto done;
    packet = av_packet_alloc();
    if (!packet) goto done;
    while (!handle->cancelled.load() && av_gettime_relative() < handle->end_us.load()) {
        handle->deadline_us = av_gettime_relative() + 10000000;
        if (av_read_frame(input, packet) < 0) break;
        if (packet->stream_index != video_index) {
            av_packet_unref(packet);
            continue;
        }
        if (packets_written == 0 && !(packet->flags & AV_PKT_FLAG_KEY)) {
            av_packet_unref(packet);
            continue;
        }
        if (first_packet_us == 0) first_packet_us = av_gettime_relative();
        const int64_t packet_ts = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
        const bool packet_has_ts = packet_ts != AV_NOPTS_VALUE;
        const int64_t packet_pts_us = packet_has_ts ?
            av_rescale_q(packet_ts, input->streams[video_index]->time_base, AV_TIME_BASE_Q) : 0;
        packet->stream_index = 0;
        av_packet_rescale_ts(packet, input->streams[video_index]->time_base,
                             output->streams[0]->time_base);
        int write_result = av_interleaved_write_frame(output, packet);
        av_packet_unref(packet);
        if (write_result < 0) {
            write_failed = true;
            break;
        }
        const int64_t receive_utc_ms = av_gettime() / 1000;
        if (handle->first_receive_utc_ms == 0)
            handle->first_receive_utc_ms = receive_utc_ms;
        handle->last_receive_utc_ms = receive_utc_ms;
        if (packet_has_ts) {
            if (!have_pts || packet_pts_us < first_pts_us) first_pts_us = packet_pts_us;
            if (!have_pts || packet_pts_us > last_pts_us) last_pts_us = packet_pts_us;
            have_pts = true;
        }
        ++packets_written;
        handle->packet_count = packets_written;
        const int64_t written_bytes = avio_tell(output->pb);
        limit_result = phase0_storage_limit_result(written_bytes, -1);
        if (limit_result != 0) break;
        const int64_t now = av_gettime_relative();
        if (last_space_check_us == 0 || now - last_space_check_us >= 5000000 ||
            written_bytes - last_space_check_bytes >= int64_t(16) * 1024 * 1024) {
            struct statvfs filesystem = {};
            if (statvfs(path, &filesystem) != 0) {
                limit_result = -11;
            } else {
                const int64_t free_bytes = int64_t(filesystem.f_bavail) * filesystem.f_frsize;
                limit_result = phase0_storage_limit_result(written_bytes, free_bytes);
            }
            last_space_check_us = now;
            last_space_check_bytes = written_bytes;
            if (limit_result != 0) break;
        }
        if (av_gettime_relative() - first_packet_us >= int64_t(max_seconds) * 1000000) break;
    }
    trailer_ok = packets_written > 0 && av_write_trailer(output) >= 0 &&
                 !write_failed;
    result = limit_result != 0 ? limit_result :
        phase0_completion_result(handle->cancelled.load(), packets_written,
            trailer_ok, first_packet_us ? av_gettime_relative() - first_packet_us : 0,
            have_pts ? last_pts_us - first_pts_us : 0, max_seconds);
    handle->source_span_us = have_pts ? last_pts_us - first_pts_us : 0;

done:
    av_packet_free(&packet);
    av_dict_free(&opts);
    if (output) {
        if (output->pb) avio_closep(&output->pb);
        avformat_free_context(output);
    }
    avformat_close_input(&input);
    if (result == 0) {
        int fd = open(path, O_RDONLY);
        if (fd < 0 || fsync(fd) != 0) result = -5;
        if (fd >= 0) close(fd);
    }
    return result;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_a_1nvr_NativeWriter_create(JNIEnv *, jobject) {
    return reinterpret_cast<jlong>(new WriterHandle());
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_a_1nvr_NativeWriter_run(JNIEnv *env, jobject, jlong value,
    jstring jurl, jstring jaddr, jstring jpath, jint seconds) {
    auto *handle = reinterpret_cast<WriterHandle *>(value);
    if (!handle || !jurl || !jaddr || !jpath || handle->running.exchange(true)) return -1;
    const char *url = env->GetStringUTFChars(jurl, nullptr);
    const char *addr = env->GetStringUTFChars(jaddr, nullptr);
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    int result = (url && addr && path) ? record(handle, url, addr, path, seconds) : -2;
    if (url) env->ReleaseStringUTFChars(jurl, url);
    if (addr) env->ReleaseStringUTFChars(jaddr, addr);
    if (path) env->ReleaseStringUTFChars(jpath, path);
    handle->running = false;
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_a_1nvr_NativeWriter_cancel(JNIEnv *, jobject, jlong value) {
    auto *handle = reinterpret_cast<WriterHandle *>(value);
    if (handle) handle->cancelled = true;
}

extern "C" JNIEXPORT jlongArray JNICALL
Java_com_example_a_1nvr_NativeWriter_stats(JNIEnv *env, jobject, jlong value) {
    auto *handle = reinterpret_cast<WriterHandle *>(value);
    if (!handle || handle->running.load()) return nullptr;
    const jlong values[4] = {handle->first_receive_utc_ms,
        handle->last_receive_utc_ms, handle->source_span_us, handle->packet_count};
    jlongArray result = env->NewLongArray(4);
    if (result) env->SetLongArrayRegion(result, 0, 4, values);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_a_1nvr_NativeWriter_destroy(JNIEnv *, jobject, jlong value) {
    auto *handle = reinterpret_cast<WriterHandle *>(value);
    if (handle && !handle->running.load()) delete handle;
}
