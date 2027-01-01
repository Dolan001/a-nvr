#include <jni.h>
#include <atomic>
#include <cstdint>
#include <mutex>
#include <fcntl.h>
#include <sys/statvfs.h>
#include <unistd.h>
#include "phase0_completion.h"
#include "active_snapshot.h"

extern "C" {
#include <libavcodec/codec_id.h>
#include <libavformat/avformat.h>
#include <libavutil/avutil.h>
#include <libavutil/mathematics.h>
#include <libavutil/time.h>
}

// Owned by one native service worker. cancel() only sets an atomic flag; the
// worker closes the demuxer after the current native call has returned.
struct ContinuousHandle {
    std::atomic<bool> cancelled{false};
    std::atomic<bool> running{false};
    std::atomic<int64_t> deadline_us{0};
    AVFormatContext *input = nullptr;
    AVPacket *pending = nullptr;
    int video_index = -1;
    int64_t pending_receive_utc_ms = 0;
    int64_t evidence[6] = {};
    std::atomic<int64_t> last_video_packet_utc_ms{0};
    std::atomic<int64_t> last_mux_write_utc_ms{0};
    std::mutex snapshot_mutex;
    ActiveSnapshot *snapshot = nullptr;
};

static int interrupted(void *opaque) {
    auto *handle = static_cast<ContinuousHandle *>(opaque);
    return handle->cancelled.load() ||
        av_gettime_relative() > handle->deadline_us.load();
}

static void close_input(ContinuousHandle *handle) {
    av_packet_free(&handle->pending);
    avformat_close_input(&handle->input);
    handle->video_index = -1;
}

static int open_input(ContinuousHandle *handle, const char *url,
                      const char *local_address) {
    if (!url || !local_address || !local_address[0] || handle->input ||
        handle->cancelled.load()) return -1;
    AVFormatContext *input = avformat_alloc_context();
    if (!input) return -2;
    handle->input = input;
    input->interrupt_callback = {interrupted, handle};
    AVDictionary *opts = nullptr;
    av_log_set_level(AV_LOG_QUIET);
    av_dict_set(&opts, "rtsp_transport", "tcp", 0);
    av_dict_set(&opts, "localaddr", local_address, 0);
    av_dict_set(&opts, "allowed_media_types", "video", 0);
    av_dict_set(&opts, "timeout", "10000000", 0);
    handle->deadline_us = av_gettime_relative() + 10000000;
    int result = avformat_open_input(&handle->input, url, nullptr, &opts);
    av_dict_free(&opts);
    if (result < 0) {
        close_input(handle);
        return -6;
    }
    handle->deadline_us = av_gettime_relative() + 10000000;
    if (avformat_find_stream_info(handle->input, nullptr) < 0) {
        close_input(handle);
        return -7;
    }
    const int video = av_find_best_stream(handle->input, AVMEDIA_TYPE_VIDEO,
                                          -1, -1, nullptr, 0);
    if (video < 0 ||
        handle->input->streams[video]->codecpar->codec_id != AV_CODEC_ID_H264) {
        close_input(handle);
        return -3;
    }
    handle->pending = av_packet_alloc();
    if (!handle->pending) {
        close_input(handle);
        return -2;
    }
    handle->video_index = video;
    return 0;
}

static int write_segment(ContinuousHandle *handle, const char *path,
                         int seconds, int64_t reserve_bytes) {
    if (!handle->input || !path || (seconds != 30 && seconds != 60 &&
        seconds != 120 && seconds != 300) ||
        reserve_bytes < int64_t(2) * 1024 * 1024 * 1024 ||
        access(path, F_OK) == 0)
        return -1;
    for (auto &value : handle->evidence) value = 0;
    handle->evidence[4] = INT64_MIN;
    handle->evidence[5] = INT64_MIN;
    AVFormatContext *output = nullptr;
    AVPacket *packet = av_packet_alloc();
    if (!packet) return -2;
    int result = -2;
    int64_t first_packet_us = 0;
    int64_t started_us = av_gettime_relative();
    int64_t min_pts_us = 0;
    int64_t max_pts_us = 0;
    int64_t last_space_check_us = 0;
    int64_t last_space_check_bytes = 0;
    int packets_written = 0;
    bool have_pts = false;
    bool rotated = false;
    bool degraded = false;
    bool read_failed = false;
    bool write_failed = false;
    int limit_result = 0;
    if (avformat_alloc_output_context2(&output, nullptr, "matroska", path) < 0 ||
        !output) goto done;
    {
        AVStream *stream = avformat_new_stream(output, nullptr);
        if (!stream || avcodec_parameters_copy(stream->codecpar,
                handle->input->streams[handle->video_index]->codecpar) < 0)
            goto done;
        stream->codecpar->codec_tag = 0;
        stream->time_base = handle->input->streams[handle->video_index]->time_base;
    }
    if (avio_open(&output->pb, path, AVIO_FLAG_WRITE) < 0 ||
        avformat_write_header(output, nullptr) < 0) goto done;
    while (!handle->cancelled.load()) {
        if (first_packet_us == 0 &&
            av_gettime_relative() - started_us > 30000000) {
            read_failed = true;
            break;
        }
        int64_t received_utc_ms = 0;
        if (handle->pending->buf) {
            av_packet_move_ref(packet, handle->pending);
            received_utc_ms = handle->pending_receive_utc_ms;
            handle->pending_receive_utc_ms = 0;
        } else {
            handle->deadline_us = av_gettime_relative() + 10000000;
            if (av_read_frame(handle->input, packet) < 0) {
                read_failed = true;
                break;
            }
            received_utc_ms = av_gettime() / 1000;
        }
        if (packet->stream_index != handle->video_index) {
            av_packet_unref(packet);
            continue;
        }
        handle->last_video_packet_utc_ms.store(received_utc_ms);
        const bool keyframe = (packet->flags & AV_PKT_FLAG_KEY) != 0;
        if (packets_written == 0 && !keyframe) {
            av_packet_unref(packet);
            continue;
        }
        const int64_t now = av_gettime_relative();
        if (packets_written > 0 && keyframe &&
            now - first_packet_us >= int64_t(seconds) * 1000000) {
            av_packet_move_ref(handle->pending, packet);
            handle->pending_receive_utc_ms = received_utc_ms;
            rotated = true;
            break;
        }
        if (first_packet_us == 0) first_packet_us = now;
        {
            std::lock_guard<std::mutex> lock(handle->snapshot_mutex);
            active_snapshot_offer(handle->snapshot, packet, received_utc_ms);
        }
        const AVStream *source = handle->input->streams[handle->video_index];
        const int64_t pts = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
        const int64_t source_pts_us = pts == AV_NOPTS_VALUE ? 0 :
            av_rescale_q(pts, source->time_base, AV_TIME_BASE_Q);
        const int64_t source_dts_us = packet->dts == AV_NOPTS_VALUE ? INT64_MIN :
            av_rescale_q(packet->dts, source->time_base, AV_TIME_BASE_Q);
        packet->stream_index = 0;
        av_packet_rescale_ts(packet, source->time_base, output->streams[0]->time_base);
        const int write_code = av_interleaved_write_frame(output, packet);
        av_packet_unref(packet);
        if (write_code < 0) {
            write_failed = true;
            break;
        }
        handle->last_mux_write_utc_ms.store(av_gettime() / 1000);
        if (handle->evidence[0] == 0) handle->evidence[0] = received_utc_ms;
        handle->evidence[1] = received_utc_ms;
        if (pts != AV_NOPTS_VALUE) {
            if (!have_pts || source_pts_us < min_pts_us) min_pts_us = source_pts_us;
            if (!have_pts || source_pts_us > max_pts_us) max_pts_us = source_pts_us;
            have_pts = true;
        }
        if (source_dts_us != INT64_MIN) {
            if (handle->evidence[4] == INT64_MIN)
                handle->evidence[4] = source_dts_us;
            handle->evidence[5] = source_dts_us;
        }
        handle->evidence[3] = ++packets_written;
        const int64_t written_bytes = avio_tell(output->pb);
        limit_result = phase0_storage_limit_result(written_bytes, -1);
        if (limit_result != 0) break;
        if (last_space_check_us == 0 || now - last_space_check_us >= 5000000 ||
            written_bytes - last_space_check_bytes >= int64_t(16) * 1024 * 1024) {
            struct statvfs filesystem = {};
            if (statvfs(path, &filesystem) != 0) limit_result = -11;
            else {
                const int64_t free_bytes =
                    int64_t(filesystem.f_bavail) * filesystem.f_frsize;
                limit_result = free_bytes < reserve_bytes ? -11 :
                    phase0_storage_limit_result(written_bytes, free_bytes);
            }
            last_space_check_us = now;
            last_space_check_bytes = written_bytes;
            if (limit_result != 0) break;
        }
        if (now - first_packet_us >= int64_t(seconds) * 3000000) {
            degraded = true;
            break;
        }
    }
    handle->evidence[2] = have_pts ? max_pts_us - min_pts_us : 0;
    {
        const bool trailer_ok = packets_written > 0 &&
            av_write_trailer(output) >= 0 && !write_failed;
        if (limit_result != 0) result = limit_result;
        else if (!trailer_ok) result = -5;
        else if (rotated) result = 0;
        else if (handle->cancelled.load()) result = 1;
        else if (degraded) result = 2;
        else if (read_failed) result = 3;
    }
done:
    av_packet_free(&packet);
    if (output) {
        if (output->pb) avio_closep(&output->pb);
        avformat_free_context(output);
    }
    if (result >= 0) {
        const int fd = open(path, O_RDONLY);
        if (fd < 0 || fsync(fd) != 0) result = -5;
        if (fd >= 0) close(fd);
    }
    return result;
}

// Image-only mode consumes compressed packets without opening a video file.
// A requested still is decoded by the separate bounded ActiveSnapshot worker.
static int monitor_images(ContinuousHandle *handle, int seconds) {
    if (!handle->input || seconds != 30 || handle->cancelled.load()) return -1;
    AVPacket *packet = av_packet_alloc();
    if (!packet) return -2;
    const int64_t end_us = av_gettime_relative() + int64_t(seconds) * 1000000;
    int result = 0;
    while (!handle->cancelled.load() && av_gettime_relative() < end_us) {
        handle->deadline_us = av_gettime_relative() + 10000000;
        if (av_read_frame(handle->input, packet) < 0) {
            result = 3;
            break;
        }
        if (packet->stream_index == handle->video_index) {
            const int64_t received_utc_ms = av_gettime() / 1000;
            handle->last_video_packet_utc_ms.store(received_utc_ms);
            std::lock_guard<std::mutex> lock(handle->snapshot_mutex);
            active_snapshot_offer(handle->snapshot, packet, received_utc_ms);
        }
        av_packet_unref(packet);
    }
    av_packet_free(&packet);
    return handle->cancelled.load() ? 1 : result;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_create(JNIEnv *, jobject) {
    return reinterpret_cast<jlong>(new ContinuousHandle());
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_open(JNIEnv *env, jobject,
    jlong value, jstring jurl, jstring jaddress) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (!handle || !jurl || !jaddress || handle->running.exchange(true)) return -1;
    const char *url = env->GetStringUTFChars(jurl, nullptr);
    const char *address = env->GetStringUTFChars(jaddress, nullptr);
    const int result = url && address ? open_input(handle, url, address) : -2;
    if (url) env->ReleaseStringUTFChars(jurl, url);
    if (address) env->ReleaseStringUTFChars(jaddress, address);
    handle->running = false;
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_writeSegment(JNIEnv *env, jobject,
    jlong value, jstring jpath, jint seconds, jlong reserve_bytes) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (!handle || !jpath || handle->running.exchange(true)) return -1;
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    const int result = path ? write_segment(handle, path, seconds,
                                           reserve_bytes) : -2;
    if (path) env->ReleaseStringUTFChars(jpath, path);
    handle->running = false;
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_monitorImages(JNIEnv *, jobject,
    jlong value, jint seconds) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (!handle || handle->running.exchange(true)) return -1;
    const int result = monitor_images(handle, seconds);
    handle->running = false;
    return result;
}

extern "C" JNIEXPORT jlongArray JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_stats(JNIEnv *env, jobject,
    jlong value) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (!handle || handle->running.load()) return nullptr;
    jlongArray values = env->NewLongArray(6);
    if (values) env->SetLongArrayRegion(values, 0, 6, handle->evidence);
    return values;
}

extern "C" JNIEXPORT jlongArray JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_progress(JNIEnv *env, jobject,
    jlong value) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (!handle) return nullptr;
    const jlong values[2] = {
        handle->last_video_packet_utc_ms.load(),
        handle->last_mux_write_utc_ms.load()
    };
    jlongArray output = env->NewLongArray(2);
    if (output) env->SetLongArrayRegion(output, 0, 2, values);
    return output;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_cancel(JNIEnv *, jobject,
    jlong value) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (handle) {
        handle->cancelled = true;
        std::lock_guard<std::mutex> lock(handle->snapshot_mutex);
        active_snapshot_cancel(handle->snapshot);
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_requestSnapshot(JNIEnv *env,
    jobject, jlong value, jstring jpath) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (!handle || !jpath || handle->cancelled.load()) return -1;
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    if (!path) return -2;
    int result = -1;
    {
        std::lock_guard<std::mutex> lock(handle->snapshot_mutex);
        if (handle->input && handle->video_index >= 0) {
            int64_t previous[5] = {};
            active_snapshot_result(handle->snapshot, previous);
            if (handle->snapshot && previous[0] == 0) result = -1;
            else {
                active_snapshot_destroy(handle->snapshot);
                handle->snapshot = active_snapshot_start(
                    handle->input->streams[handle->video_index]->codecpar, path);
                result = handle->snapshot ? 0 : -2;
            }
        }
    }
    env->ReleaseStringUTFChars(jpath, path);
    return result;
}

extern "C" JNIEXPORT jlongArray JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_snapshotResult(JNIEnv *env,
    jobject, jlong value) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (!handle) return nullptr;
    int64_t result[5] = {};
    {
        std::lock_guard<std::mutex> lock(handle->snapshot_mutex);
        active_snapshot_result(handle->snapshot, result);
    }
    jlongArray output = env->NewLongArray(5);
    if (output) env->SetLongArrayRegion(output, 0, 5, result);
    return output;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_a_1nvr_ContinuousNativeWriter_destroy(JNIEnv *, jobject,
    jlong value) {
    auto *handle = reinterpret_cast<ContinuousHandle *>(value);
    if (handle && !handle->running.load()) {
        {
            std::lock_guard<std::mutex> lock(handle->snapshot_mutex);
            active_snapshot_destroy(handle->snapshot);
            handle->snapshot = nullptr;
        }
        close_input(handle);
        delete handle;
    }
}
