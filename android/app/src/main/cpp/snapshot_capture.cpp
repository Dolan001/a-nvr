#include <jni.h>
#include <atomic>
#include <cstdint>
#include <fcntl.h>
#include <unistd.h>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/imgutils.h>
#include <libavutil/time.h>
#include <libswscale/swscale.h>
}

// A single bounded still-image operation. No continuous decoder is left running.
struct SnapshotHandle {
    std::atomic<bool> cancelled{false};
    std::atomic<bool> running{false};
    std::atomic<int64_t> deadline_us{0};
};

static int interrupted(void *opaque) {
    auto *handle = static_cast<SnapshotHandle *>(opaque);
    return handle->cancelled.load() ||
        av_gettime_relative() > handle->deadline_us.load();
}

static int write_all_exclusive(const char *path, const uint8_t *data, int size) {
    if (!path || !data || size < 100 || size > 8 * 1024 * 1024 ||
        data[0] != 0xff || data[1] != 0xd8 ||
        data[size - 2] != 0xff || data[size - 1] != 0xd9) return -1;
    int fd = open(path, O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC, 0600);
    if (fd < 0) return -1;
    int result = 0;
    int written = 0;
    while (written < size) {
        const ssize_t count = write(fd, data + written, size - written);
        if (count <= 0) { result = -1; break; }
        written += static_cast<int>(count);
    }
    if (result == 0 && fsync(fd) != 0) result = -1;
    if (close(fd) != 0) result = -1;
    return result;
}

static int capture(SnapshotHandle *handle, const char *url,
                   const char *local_address, const char *path,
                   int64_t *out) {
    if (!url || !local_address || !local_address[0] || !path ||
        handle->cancelled.load()) return -1;
    int result = -2;
    AVFormatContext *input = avformat_alloc_context();
    AVCodecContext *decoder = nullptr;
    AVCodecContext *encoder = nullptr;
    AVPacket *packet = nullptr;
    AVPacket *jpeg = nullptr;
    AVFrame *frame = nullptr;
    AVFrame *scaled = nullptr;
    SwsContext *scaler = nullptr;
    AVDictionary *opts = nullptr;
    int video = -1;
    int output_width = 0;
    int output_height = 0;
    int64_t frame_utc_ms = 0;
    bool keyframe_seen = false;
    if (!input) return -2;
    input->interrupt_callback = {interrupted, handle};
    av_log_set_level(AV_LOG_QUIET);
    av_dict_set(&opts, "rtsp_transport", "tcp", 0);
    av_dict_set(&opts, "localaddr", local_address, 0);
    av_dict_set(&opts, "allowed_media_types", "video", 0);
    av_dict_set(&opts, "timeout", "10000000", 0);
    av_dict_set(&opts, "probesize", "32768", 0);
    av_dict_set(&opts, "analyzeduration", "5000000", 0);
    handle->deadline_us = av_gettime_relative() + 10000000;
    if (avformat_open_input(&input, url, nullptr, &opts) < 0) {
        result = -3;
        goto done;
    }
    handle->deadline_us = av_gettime_relative() + 10000000;
    if (avformat_find_stream_info(input, nullptr) < 0) {
        result = -3;
        goto done;
    }
    video = av_find_best_stream(input, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (video < 0 || input->streams[video]->codecpar->codec_id != AV_CODEC_ID_H264 ||
        input->streams[video]->codecpar->width <= 0 ||
        input->streams[video]->codecpar->height <= 0 ||
        input->streams[video]->codecpar->width > 3840 ||
        input->streams[video]->codecpar->height > 2160) {
        result = -4;
        goto done;
    }
    {
        const AVCodec *codec = avcodec_find_decoder(AV_CODEC_ID_H264);
        if (!codec) { result = -4; goto done; }
        decoder = avcodec_alloc_context3(codec);
        if (!decoder || avcodec_parameters_to_context(decoder,
                input->streams[video]->codecpar) < 0 ||
            avcodec_open2(decoder, codec, nullptr) < 0) {
            result = -4;
            goto done;
        }
    }
    packet = av_packet_alloc();
    jpeg = av_packet_alloc();
    frame = av_frame_alloc();
    scaled = av_frame_alloc();
    if (!packet || !jpeg || !frame || !scaled) goto done;
    handle->deadline_us = av_gettime_relative() + 10000000;
    while (!handle->cancelled.load() &&
           av_gettime_relative() < handle->deadline_us.load()) {
        if (av_read_frame(input, packet) < 0) { result = -3; break; }
        if (packet->stream_index != video) { av_packet_unref(packet); continue; }
        if (packet->flags & AV_PKT_FLAG_KEY) keyframe_seen = true;
        if (!keyframe_seen) { av_packet_unref(packet); continue; }
        const int64_t received_utc_ms = av_gettime() / 1000;
        const int sent = avcodec_send_packet(decoder, packet);
        av_packet_unref(packet);
        if (sent < 0 && sent != AVERROR(EAGAIN)) { result = -5; break; }
        const int decoded = avcodec_receive_frame(decoder, frame);
        if (decoded == AVERROR(EAGAIN)) continue;
        if (decoded < 0) { result = -5; break; }
        frame_utc_ms = received_utc_ms;
        result = 0;
        break;
    }
    if (result != 0) goto done;
    output_width = frame->width > 1280 ? 1280 : frame->width;
    output_width &= ~1;
    output_height = static_cast<int>((int64_t(frame->height) * output_width /
        frame->width)) & ~1;
    if (output_width < 2 || output_height < 2 || output_height > 2160) {
        result = -4;
        goto done;
    }
    scaled->format = AV_PIX_FMT_YUVJ420P;
    scaled->width = output_width;
    scaled->height = output_height;
    if (av_frame_get_buffer(scaled, 32) < 0) goto done;
    scaler = sws_getContext(frame->width, frame->height,
        static_cast<AVPixelFormat>(frame->format), output_width, output_height,
        AV_PIX_FMT_YUVJ420P, SWS_BILINEAR, nullptr, nullptr, nullptr);
    if (!scaler || sws_scale(scaler, frame->data, frame->linesize, 0,
        frame->height, scaled->data, scaled->linesize) != output_height) goto done;
    {
        const AVCodec *codec = avcodec_find_encoder(AV_CODEC_ID_MJPEG);
        if (!codec) { result = -6; goto done; }
        encoder = avcodec_alloc_context3(codec);
        if (!encoder) goto done;
        encoder->width = output_width;
        encoder->height = output_height;
        encoder->pix_fmt = AV_PIX_FMT_YUVJ420P;
        encoder->time_base = {1, 25};
        encoder->flags |= AV_CODEC_FLAG_QSCALE;
        encoder->global_quality = FF_QP2LAMBDA * 4;
        if (avcodec_open2(encoder, codec, nullptr) < 0 ||
            avcodec_send_frame(encoder, scaled) < 0 ||
            avcodec_receive_packet(encoder, jpeg) < 0) {
            result = -6;
            goto done;
        }
    }
    if (handle->cancelled.load()) { result = -7; goto done; }
    if (write_all_exclusive(path, jpeg->data, jpeg->size) != 0) {
        result = -8;
        goto done;
    }
    out[1] = output_width;
    out[2] = output_height;
    out[3] = frame_utc_ms;
    out[4] = jpeg->size;
done:
    av_dict_free(&opts);
    sws_freeContext(scaler);
    av_frame_free(&scaled);
    av_frame_free(&frame);
    av_packet_free(&jpeg);
    av_packet_free(&packet);
    avcodec_free_context(&encoder);
    avcodec_free_context(&decoder);
    avformat_close_input(&input);
    return handle->cancelled.load() ? -7 : result;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_a_1nvr_SnapshotNative_create(JNIEnv *, jobject) {
    return reinterpret_cast<jlong>(new SnapshotHandle());
}

extern "C" JNIEXPORT jlongArray JNICALL
Java_com_example_a_1nvr_SnapshotNative_capture(JNIEnv *env, jobject,
    jlong value, jstring jurl, jstring jaddress, jstring jpath) {
    auto *handle = reinterpret_cast<SnapshotHandle *>(value);
    if (!handle || !jurl || !jaddress || !jpath || handle->running.exchange(true))
        return nullptr;
    const char *url = env->GetStringUTFChars(jurl, nullptr);
    const char *address = env->GetStringUTFChars(jaddress, nullptr);
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    int64_t values[5] = {};
    values[0] = url && address && path ? capture(handle, url, address, path, values) : -2;
    if (url) env->ReleaseStringUTFChars(jurl, url);
    if (address) env->ReleaseStringUTFChars(jaddress, address);
    if (path) env->ReleaseStringUTFChars(jpath, path);
    handle->running = false;
    jlongArray output = env->NewLongArray(5);
    if (output) env->SetLongArrayRegion(output, 0, 5, values);
    return output;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_a_1nvr_SnapshotNative_cancel(JNIEnv *, jobject, jlong value) {
    auto *handle = reinterpret_cast<SnapshotHandle *>(value);
    if (handle) handle->cancelled = true;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_a_1nvr_SnapshotNative_destroy(JNIEnv *, jobject, jlong value) {
    auto *handle = reinterpret_cast<SnapshotHandle *>(value);
    if (handle && !handle->running.load()) delete handle;
}
